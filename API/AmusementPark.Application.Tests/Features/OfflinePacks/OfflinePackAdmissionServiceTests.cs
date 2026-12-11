using AmusementPark.Application.Features.BackgroundJobs.Models;
using AmusementPark.Application.Features.BackgroundJobs.Ports;
using AmusementPark.Application.Features.OfflinePacks.Models;
using AmusementPark.Application.Features.OfflinePacks.Ports;
using AmusementPark.Application.Features.OfflinePacks.Services;
using Moq;
using Xunit;

namespace AmusementPark.Application.Tests.Features.OfflinePacks;

public sealed class OfflinePackAdmissionServiceTests
{
    [Theory]
    [InlineData(false, false)]
    [InlineData(true, false)]
    [InlineData(true, true)]
    public async Task DeniedAdmissionNeverEnqueues(bool enabled, bool approved)
    {
        OfflinePackBuildRequest request = new OfflinePackBuildRequest("fixture-park", "fixture-r1", 1, "fr", "essential");
        Mock<IOfflinePackProjectionApprovalReader> approvals = new Mock<IOfflinePackProjectionApprovalReader>(MockBehavior.Strict);
        Mock<IOfflinePackAdmissionLedger> ledger = new Mock<IOfflinePackAdmissionLedger>(MockBehavior.Strict);
        Mock<IDurableBackgroundJobRepository> jobs = new Mock<IDurableBackgroundJobRepository>(MockBehavior.Strict);
        OfflinePackBuildInput fixture = OfflinePackBuilderTests.Fixture();
        if (enabled)
        {
            approvals.Setup(x => x.ReadAsync(request, It.IsAny<CancellationToken>())).ReturnsAsync(approved
                ? new OfflinePackProjectionApproval(new string('a',64), fixture.CatalogRightId, fixture.ManifestTemplate, fixture.ValidationContext)
                : null);
        }
        if (enabled && approved)
        {
            ledger.Setup(x => x.TryReserveAsync(request, It.IsAny<CancellationToken>())).ReturnsAsync(false);
        }
        Mock<IOfflinePackGenerationLock> mutex = new(MockBehavior.Strict);
        if (enabled)
        {
            mutex.Setup(x => x.TryAcquireAsync(It.IsAny<CancellationToken>())).ReturnsAsync(new OfflinePackTestLockHandle());
        }
        OfflinePackAdmissionService service = new OfflinePackAdmissionService(new(enabled), approvals.Object, ledger.Object, jobs.Object, mutex.Object);
        Assert.Null(await service.TryEnqueueAsync(request, CancellationToken.None));
        jobs.VerifyNoOtherCalls();
    }

    [Fact]
    public async Task BusyGenerationMutexNeverReadsApprovalOrReserves()
    {
        OfflinePackBuildRequest request = new("fixture-park", "fixture-r1", 1, "fr", "essential");
        Mock<IOfflinePackGenerationLock> mutex = new(MockBehavior.Strict);
        mutex.Setup(x => x.TryAcquireAsync(It.IsAny<CancellationToken>())).ReturnsAsync((IAsyncDisposable?)null);
        OfflinePackAdmissionService service = new(new(true),
            new Mock<IOfflinePackProjectionApprovalReader>(MockBehavior.Strict).Object,
            new Mock<IOfflinePackAdmissionLedger>(MockBehavior.Strict).Object,
            new Mock<IDurableBackgroundJobRepository>(MockBehavior.Strict).Object, mutex.Object);
        Assert.Null(await service.TryEnqueueAsync(request, CancellationToken.None));
    }

    [Fact]
    public async Task InterruptedEnqueueReusesSameReservationAndDurableIdentity()
    {
        OfflinePackBuildRequest request = new OfflinePackBuildRequest("fixture-park", "fixture-r1", 1, "fr", "essential");
        OfflinePackBuildInput fixture = OfflinePackBuilderTests.Fixture();
        Mock<IOfflinePackProjectionApprovalReader> approvals = new Mock<IOfflinePackProjectionApprovalReader>();
        approvals.Setup(x => x.ReadAsync(request, It.IsAny<CancellationToken>())).ReturnsAsync(
            new OfflinePackProjectionApproval(new string('a',64), fixture.CatalogRightId, fixture.ManifestTemplate, fixture.ValidationContext));
        Mock<IOfflinePackAdmissionLedger> ledger = new Mock<IOfflinePackAdmissionLedger>();
        ledger.Setup(x => x.TryReserveAsync(request, It.IsAny<CancellationToken>())).ReturnsAsync(true);
        Mock<IDurableBackgroundJobRepository> jobs = new Mock<IDurableBackgroundJobRepository>();
        List<EnqueueExactBackgroundJobRequest> requests = new List<EnqueueExactBackgroundJobRequest>();
        jobs.Setup(x => x.EnqueueExactAsync(It.IsAny<EnqueueExactBackgroundJobRequest>(), It.IsAny<CancellationToken>()))
            .Returns((EnqueueExactBackgroundJobRequest queued, CancellationToken _) =>
            {
                requests.Add(queued);
                return Task.FromException<DurableBackgroundJob>(new IOException("synthetic outage"));
            });
        Mock<IOfflinePackGenerationLock> mutex = new(MockBehavior.Strict);
        mutex.Setup(x => x.TryAcquireAsync(It.IsAny<CancellationToken>())).ReturnsAsync(() => new OfflinePackTestLockHandle());
        OfflinePackAdmissionService service = new OfflinePackAdmissionService(new(true), approvals.Object, ledger.Object, jobs.Object, mutex.Object);
        await Assert.ThrowsAsync<IOException>(() => service.TryEnqueueAsync(request, CancellationToken.None));
        await Assert.ThrowsAsync<IOException>(() => service.TryEnqueueAsync(request, CancellationToken.None));
        Assert.Equal(2, requests.Count);
        Assert.All(requests, x => Assert.Equal(request.IdempotencyKey, x.IdempotencyKey));
        Assert.Equal(requests[0].Payload.GetRawText(), requests[1].Payload.GetRawText());
        Assert.NotEqual(request.IdempotencyKey, (request with { Locale = "en" }).IdempotencyKey);
    }
}
