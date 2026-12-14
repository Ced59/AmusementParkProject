using System.Text.Json;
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
            ledger.Setup(x => x.ReconcileTerminalAsync(It.IsAny<CancellationToken>())).ReturnsAsync(0);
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

    [Theory]
    [InlineData(DurableBackgroundJobStatus.Pending, false)]
    [InlineData(DurableBackgroundJobStatus.DeadLetter, true)]
    [InlineData(DurableBackgroundJobStatus.Cancelled, true)]
    [InlineData(DurableBackgroundJobStatus.Succeeded, true)]
    public async Task FullQuotaRecoversThenEnqueuesAndTerminalReplayReconciles(DurableBackgroundJobStatus status, bool terminal)
    {
        OfflinePackBuildRequest request = new("fixture-park", "fixture-r1", 1, "fr", "essential");
        OfflinePackBuildInput fixture = OfflinePackBuilderTests.Fixture();
        Mock<IOfflinePackProjectionApprovalReader> approvals = new(MockBehavior.Strict);
        approvals.Setup(x => x.ReadAsync(request, It.IsAny<CancellationToken>())).ReturnsAsync(
            new OfflinePackProjectionApproval(new string('a',64), fixture.CatalogRightId, fixture.ManifestTemplate, fixture.ValidationContext));
        Mock<IOfflinePackAdmissionLedger> ledger = new(MockBehavior.Strict);
        ledger.SetupSequence(x => x.TryReserveAsync(request, It.IsAny<CancellationToken>())).ReturnsAsync(false).ReturnsAsync(true);
        ledger.Setup(x => x.ReconcileTerminalAsync(It.IsAny<CancellationToken>())).ReturnsAsync(1);
        ledger.Setup(x => x.ConfirmEnqueuedAsync(request, It.IsAny<CancellationToken>())).ReturnsAsync(true);
        Mock<IOfflinePackGenerationLock> mutex = new(MockBehavior.Strict);
        OfflinePackTestLockHandle handle = new();
        mutex.Setup(x => x.TryAcquireAsync(It.IsAny<CancellationToken>())).ReturnsAsync(handle);
        DateTime now = DateTime.UtcNow;
        DurableBackgroundJob job = new("fixture-job", OfflinePackGenerationJobHandler.Kind, null, request.IdempotencyKey, 1,
            JsonSerializer.SerializeToElement(request), null, null, status, 0, 0, now, null, null, null, now, now,
            terminal ? now : null, null, null);
        Mock<IDurableBackgroundJobRepository> jobs = new(MockBehavior.Strict);
        jobs.Setup(x => x.EnqueueExactAsync(It.Is<EnqueueExactBackgroundJobRequest>(q => q.IdempotencyKey == request.IdempotencyKey),
            It.IsAny<CancellationToken>())).ReturnsAsync(job);
        OfflinePackAdmissionService service = new(new(true), approvals.Object, ledger.Object, jobs.Object, mutex.Object);
        Assert.Same(job, await service.TryEnqueueAsync(request, CancellationToken.None));
        ledger.Verify(x => x.TryReserveAsync(request, It.IsAny<CancellationToken>()), Times.Exactly(2));
        ledger.Verify(x => x.ReconcileTerminalAsync(It.IsAny<CancellationToken>()), Times.Exactly(terminal ? 2 : 1));
        Assert.Equal(1, handle.DisposeCount);
    }

    [Fact]
    public async Task RecoveryReplaysOnlyApprovedJournalIdentityAndConfirmsDurableEnqueue()
    {
        OfflinePackBuildRequest request = new("fixture-park", "fixture-r1", 1, "fr", "essential");
        OfflinePackBuildRequest withdrawn = request with { RevisionId = "fixture-r2", RevisionSequence = 2 };
        OfflinePackBuildInput fixture = OfflinePackBuilderTests.Fixture();
        Mock<IOfflinePackProjectionApprovalReader> approvals = new(MockBehavior.Strict);
        approvals.Setup(x => x.ReadAsync(request, It.IsAny<CancellationToken>())).ReturnsAsync(
            new OfflinePackProjectionApproval(new string('a',64), fixture.CatalogRightId, fixture.ManifestTemplate, fixture.ValidationContext));
        approvals.Setup(x => x.ReadAsync(withdrawn, It.IsAny<CancellationToken>())).ReturnsAsync((OfflinePackProjectionApproval?)null);
        Mock<IOfflinePackAdmissionLedger> ledger = new(MockBehavior.Strict);
        ledger.Setup(x => x.ReadUnconfirmedAsync(It.IsAny<CancellationToken>())).ReturnsAsync(new[] { withdrawn, request });
        ledger.Setup(x => x.IsReservedAsync(It.IsAny<OfflinePackBuildRequest>(), It.IsAny<CancellationToken>())).ReturnsAsync(true);
        ledger.Setup(x => x.ConfirmEnqueuedAsync(request, It.IsAny<CancellationToken>())).ReturnsAsync(true);
        Mock<IOfflinePackGenerationLock> mutex = new(MockBehavior.Strict);
        OfflinePackTestLockHandle handle = new();
        mutex.Setup(x => x.TryAcquireAsync(It.IsAny<CancellationToken>())).ReturnsAsync(handle);
        DateTime now = DateTime.UtcNow;
        DurableBackgroundJob job = new("fixture-job", OfflinePackGenerationJobHandler.Kind, null, request.IdempotencyKey, 1,
            JsonSerializer.SerializeToElement(request), null, null, DurableBackgroundJobStatus.Pending, 0, 0, now, null, null, null,
            now, now, null, null, null);
        Mock<IDurableBackgroundJobRepository> jobs = new(MockBehavior.Strict);
        jobs.Setup(x => x.EnqueueExactAsync(It.Is<EnqueueExactBackgroundJobRequest>(q => q.IdempotencyKey == request.IdempotencyKey),
            It.IsAny<CancellationToken>())).ReturnsAsync(job);
        OfflinePackAdmissionService service = new(new(true), approvals.Object, ledger.Object, jobs.Object, mutex.Object);
        Assert.Equal(1, await service.RecoverUnconfirmedAsync(CancellationToken.None));
        ledger.Verify(x => x.ConfirmEnqueuedAsync(request, It.IsAny<CancellationToken>()), Times.Once);
        jobs.Verify(x => x.EnqueueExactAsync(It.IsAny<EnqueueExactBackgroundJobRequest>(), It.IsAny<CancellationToken>()), Times.Once);
        Assert.Equal(1, handle.DisposeCount);
    }

    [Theory]
    [InlineData(false, false)]
    [InlineData(true, false)]
    [InlineData(true, true)]
    public async Task MaintenanceOnlyReconcilesAndReadsJournalWithPolicyAndOwnedMutex(bool enabled, bool acquired)
    {
        Mock<IOfflinePackAdmissionLedger> ledger = new(MockBehavior.Strict);
        Mock<IOfflinePackGenerationLock> mutex = new(MockBehavior.Strict);
        OfflinePackTestLockHandle handle = new();
        if (enabled)
        {
            mutex.Setup(x => x.TryAcquireAsync(It.IsAny<CancellationToken>()))
                .ReturnsAsync(acquired ? handle : (IAsyncDisposable?)null);
        }
        if (enabled && acquired)
        {
            MockSequence sequence = new();
            ledger.InSequence(sequence).Setup(x => x.ReconcileTerminalAsync(It.IsAny<CancellationToken>())).ReturnsAsync(2);
            ledger.InSequence(sequence).Setup(x => x.ReadUnconfirmedAsync(It.IsAny<CancellationToken>()))
                .ReturnsAsync(Array.Empty<OfflinePackBuildRequest>());
        }
        OfflinePackAdmissionService service = new(new(enabled),
            new Mock<IOfflinePackProjectionApprovalReader>(MockBehavior.Strict).Object, ledger.Object,
            new Mock<IDurableBackgroundJobRepository>(MockBehavior.Strict).Object, mutex.Object);
        Assert.Equal((enabled && acquired ? 2 : 0, 0), await service.RunMaintenanceAsync(CancellationToken.None));
        Assert.Equal(enabled && acquired ? 1 : 0, handle.DisposeCount);
        ledger.Verify(x => x.ReconcileTerminalAsync(It.IsAny<CancellationToken>()), enabled && acquired ? Times.Once() : Times.Never());
        ledger.Verify(x => x.ReadUnconfirmedAsync(It.IsAny<CancellationToken>()), enabled && acquired ? Times.Once() : Times.Never());
    }

    [Fact]
    public async Task FailedMaintenanceNeverReplaysAndDisposesMutex()
    {
        Mock<IOfflinePackAdmissionLedger> ledger = new(MockBehavior.Strict);
        ledger.Setup(x => x.ReconcileTerminalAsync(It.IsAny<CancellationToken>())).ThrowsAsync(new IOException("fixture"));
        Mock<IOfflinePackGenerationLock> mutex = new(MockBehavior.Strict);
        OfflinePackTestLockHandle handle = new();
        mutex.Setup(x => x.TryAcquireAsync(It.IsAny<CancellationToken>())).ReturnsAsync(handle);
        OfflinePackAdmissionService service = new(new(true),
            new Mock<IOfflinePackProjectionApprovalReader>(MockBehavior.Strict).Object, ledger.Object,
            new Mock<IDurableBackgroundJobRepository>(MockBehavior.Strict).Object, mutex.Object);
        await Assert.ThrowsAsync<IOException>(() => service.RunMaintenanceAsync(CancellationToken.None));
        ledger.Verify(x => x.ReadUnconfirmedAsync(It.IsAny<CancellationToken>()), Times.Never);
        Assert.Equal(1, handle.DisposeCount);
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
