using System.Threading.Channels;
using AmusementPark.Application.Features.BackgroundJobs.Ports;
using AmusementPark.Application.Features.OfflinePacks.Models;
using AmusementPark.Application.Features.OfflinePacks.Ports;
using AmusementPark.Application.Features.OfflinePacks.Services;
using AmusementPark.Infrastructure.Services.OfflinePacks;
using Microsoft.Extensions.DependencyInjection;
using Microsoft.Extensions.Logging.Abstractions;
using Moq;
using Xunit;

namespace AmusementPark.Infrastructure.Tests.Services.OfflinePacks;

public sealed class OfflinePackAdmissionMaintenanceBackgroundServiceTests
{
    [Fact]
    public async Task PassUsesTheOptionalCleanupAndStopsWhenItsFenceIsUnavailable()
    {
        Mock<IOfflinePackAdmissionLedger> ledger = new(MockBehavior.Strict);
        ledger.Setup(x => x.ReconcileTerminalAsync(It.IsAny<CancellationToken>())).ReturnsAsync(0);
        ledger.Setup(x => x.ReadUnconfirmedAsync(It.IsAny<CancellationToken>()))
            .ReturnsAsync(Array.Empty<OfflinePackBuildRequest>());
        Mock<IOfflinePackMaintenanceFence> fence = new(MockBehavior.Strict);
        fence.Setup(x => x.TryEnterAsync(It.IsAny<CancellationToken>())).ReturnsAsync((IAsyncDisposable?)null);
        OfflinePackCleanupService cleanup = new(fence.Object,
            new Mock<IOfflinePackGenerationLock>(MockBehavior.Strict).Object,
            new Mock<IOfflinePackCleanupInventory>(MockBehavior.Strict).Object,
            new Mock<IOfflinePackCleanupObjectStore>(MockBehavior.Strict).Object);
        await using ServiceProvider provider = CreateProvider(() => ledger.Object, cleanup);
        OfflinePackAdmissionMaintenanceBackgroundService worker = new(
            provider.GetRequiredService<IServiceScopeFactory>(),
            NullLogger<OfflinePackAdmissionMaintenanceBackgroundService>.Instance);
        await worker.RunOnceAsync(CancellationToken.None);
        fence.Verify(x => x.TryEnterAsync(It.Is<CancellationToken>(t => t.CanBeCanceled)), Times.Once);
    }

    [Fact]
    public async Task WaitsForPassAndAsyncScopeDisposalThenContinuesAfterFailure()
    {
        using CancellationTokenSource timeout = new(TimeSpan.FromSeconds(15));
        CancellationToken ct = timeout.Token;
        Channel<(TimeSpan Interval, TaskCompletionSource Release)> delays =
            Channel.CreateUnbounded<(TimeSpan, TaskCompletionSource)>();
        TaskCompletionSource firstEntered = new(TaskCreationOptions.RunContinuationsAsynchronously);
        TaskCompletionSource finishFirst = new(TaskCreationOptions.RunContinuationsAsynchronously);
        TaskCompletionSource disposingFirst = new(TaskCreationOptions.RunContinuationsAsynchronously);
        TaskCompletionSource finishDisposal = new(TaskCreationOptions.RunContinuationsAsynchronously);

        Mock<IOfflinePackAdmissionLedger> first = new(MockBehavior.Strict);
        first.Setup(x => x.ReconcileTerminalAsync(It.IsAny<CancellationToken>()))
            .Returns(async (CancellationToken token) =>
            {
                firstEntered.TrySetResult();
                await finishFirst.Task.WaitAsync(token);
                return 1;
            });
        first.Setup(x => x.ReadUnconfirmedAsync(It.IsAny<CancellationToken>()))
            .ReturnsAsync(Array.Empty<OfflinePackBuildRequest>());
        Mock<IAsyncDisposable> firstDisposable = first.As<IAsyncDisposable>();
        firstDisposable.Setup(x => x.DisposeAsync()).Returns(() =>
        {
            disposingFirst.TrySetResult();
            return new ValueTask(finishDisposal.Task);
        });

        Mock<IOfflinePackAdmissionLedger> second = new(MockBehavior.Strict);
        second.Setup(x => x.ReconcileTerminalAsync(It.IsAny<CancellationToken>()))
            .ThrowsAsync(new IOException("fixture maintenance failure"));
        Mock<IAsyncDisposable> secondDisposable = second.As<IAsyncDisposable>();
        secondDisposable.Setup(x => x.DisposeAsync()).Returns(ValueTask.CompletedTask);
        int scopesCreated = 0;
        await using ServiceProvider provider = CreateProvider(() =>
        {
            int index = Interlocked.Increment(ref scopesCreated);
            return index == 1 ? first.Object : second.Object;
        });
        using OfflinePackAdmissionMaintenanceBackgroundService worker = CreateWorker(provider, delays);
        try
        {
            await worker.StartAsync(ct);
            (TimeSpan interval, TaskCompletionSource release) = await delays.Reader.ReadAsync(ct);
            Assert.Equal(TimeSpan.FromMinutes(5), interval);
            Assert.Equal(0, Volatile.Read(ref scopesCreated));
            release.SetResult();

            await firstEntered.Task.WaitAsync(ct);
            Assert.Equal(1, Volatile.Read(ref scopesCreated));
            Assert.False(delays.Reader.TryRead(out _));
            finishFirst.SetResult();

            await disposingFirst.Task.WaitAsync(ct);
            Assert.False(delays.Reader.TryRead(out _));
            finishDisposal.SetResult();

            (interval, release) = await delays.Reader.ReadAsync(ct);
            Assert.Equal(TimeSpan.FromMinutes(5), interval);
            firstDisposable.Verify(x => x.DisposeAsync(), Times.Once);
            Assert.Equal(1, Volatile.Read(ref scopesCreated));
            release.SetResult();

            // The second pass fails. A new delay demonstrates the loop survived
            // both the failure and the async disposal of the failed scope.
            (interval, _) = await delays.Reader.ReadAsync(ct);
            Assert.Equal(TimeSpan.FromMinutes(5), interval);
            Assert.Equal(2, Volatile.Read(ref scopesCreated));
            secondDisposable.Verify(x => x.DisposeAsync(), Times.Once);
            second.Verify(x => x.ReadUnconfirmedAsync(It.IsAny<CancellationToken>()), Times.Never);
            await worker.StopAsync(ct);
            Assert.Equal(2, Volatile.Read(ref scopesCreated));
            Assert.False(delays.Reader.TryRead(out _));
        }
        finally
        {
            finishFirst.TrySetResult();
            finishDisposal.TrySetResult();
            using CancellationTokenSource stop = new(TimeSpan.FromSeconds(5));
            await worker.StopAsync(stop.Token);
        }
    }

    [Fact]
    public async Task StopDuringMaintenanceCancelsPassAndDisposesScopeWithoutAnotherDelay()
    {
        using CancellationTokenSource timeout = new(TimeSpan.FromSeconds(15));
        CancellationToken ct = timeout.Token;
        Channel<(TimeSpan Interval, TaskCompletionSource Release)> delays =
            Channel.CreateUnbounded<(TimeSpan, TaskCompletionSource)>();
        TaskCompletionSource entered = new(TaskCreationOptions.RunContinuationsAsynchronously);
        TaskCompletionSource cancelled = new(TaskCreationOptions.RunContinuationsAsynchronously);
        Mock<IOfflinePackAdmissionLedger> ledger = new(MockBehavior.Strict);
        ledger.Setup(x => x.ReconcileTerminalAsync(It.IsAny<CancellationToken>()))
            .Returns(async (CancellationToken token) =>
            {
                entered.TrySetResult();
                try
                {
                    await Task.Delay(Timeout.InfiniteTimeSpan, token);
                    return 0;
                }
                finally
                {
                    if (token.IsCancellationRequested)
                    {
                        cancelled.TrySetResult();
                    }
                }
            });
        Mock<IAsyncDisposable> disposable = ledger.As<IAsyncDisposable>();
        disposable.Setup(x => x.DisposeAsync()).Returns(ValueTask.CompletedTask);
        await using ServiceProvider provider = CreateProvider(() => ledger.Object);
        using OfflinePackAdmissionMaintenanceBackgroundService worker = CreateWorker(provider, delays);
        try
        {
            await worker.StartAsync(ct);
            (TimeSpan interval, TaskCompletionSource release) = await delays.Reader.ReadAsync(ct);
            Assert.Equal(TimeSpan.FromMinutes(5), interval);
            release.SetResult();
            await entered.Task.WaitAsync(ct);

            await worker.StopAsync(ct);
            await cancelled.Task.WaitAsync(ct);
            disposable.Verify(x => x.DisposeAsync(), Times.Once);
            ledger.Verify(x => x.ReadUnconfirmedAsync(It.IsAny<CancellationToken>()), Times.Never);
            Assert.False(delays.Reader.TryRead(out _));
        }
        finally
        {
            using CancellationTokenSource stop = new(TimeSpan.FromSeconds(5));
            await worker.StopAsync(stop.Token);
        }
    }

    private static ServiceProvider CreateProvider(Func<IOfflinePackAdmissionLedger> createLedger, OfflinePackCleanupService? cleanup = null)
    {
        ServiceCollection services = new();
        if (cleanup is not null)
        {
            services.AddSingleton(cleanup);
        }
        services.AddSingleton(new OfflinePackGenerationPolicy(true));
        services.AddSingleton(new Mock<IOfflinePackProjectionApprovalReader>(MockBehavior.Strict).Object);
        services.AddSingleton(new Mock<IDurableBackgroundJobRepository>(MockBehavior.Strict).Object);
        services.AddScoped<IOfflinePackAdmissionLedger>(_ => createLedger());
        services.AddScoped<IOfflinePackGenerationLock>(_ =>
        {
            Mock<IOfflinePackGenerationLock> mutex = new(MockBehavior.Strict);
            Mock<IAsyncDisposable> handle = new(MockBehavior.Strict);
            handle.Setup(x => x.DisposeAsync()).Returns(ValueTask.CompletedTask);
            mutex.Setup(x => x.TryAcquireAsync(It.IsAny<CancellationToken>())).ReturnsAsync(handle.Object);
            return mutex.Object;
        });
        services.AddScoped<OfflinePackAdmissionService>();
        return services.BuildServiceProvider();
    }

    private static OfflinePackAdmissionMaintenanceBackgroundService CreateWorker(ServiceProvider provider,
        Channel<(TimeSpan Interval, TaskCompletionSource Release)> delays)
    {
        return new OfflinePackAdmissionMaintenanceBackgroundService(
            provider.GetRequiredService<IServiceScopeFactory>(),
            NullLogger<OfflinePackAdmissionMaintenanceBackgroundService>.Instance,
            async (interval, token) =>
            {
                TaskCompletionSource release = new(TaskCreationOptions.RunContinuationsAsynchronously);
                await delays.Writer.WriteAsync((interval, release), token);
                await release.Task.WaitAsync(token);
            });
    }
}
