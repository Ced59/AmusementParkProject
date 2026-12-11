using AmusementPark.Application.Features.BackgroundJobs.Ports;
using AmusementPark.Application.Features.OfflinePacks.Models;
using AmusementPark.Application.Features.OfflinePacks.Ports;
using AmusementPark.Application.Features.OfflinePacks.Services;
using Moq;
using Xunit;

namespace AmusementPark.Application.Tests.Features.OfflinePacks;

public sealed class OfflinePackDemandAdmissionServiceTests
{
    private static readonly OfflinePackDemandRequest Scope = new("fixture-park", "fr", "essential");
    private static readonly OfflinePackBuildRequest Revision = new("fixture-park", "fixture-r1", 1, "fr", "essential");

    [Theory]
    [InlineData(false, true, true)]
    [InlineData(true, false, true)]
    [InlineData(true, true, false)]
    public async Task DisabledInvalidOrDeniedScopeCannotReadApproval(bool enabled, bool valid, bool allowed)
    {
        OfflinePackDemandRequest scope = valid ? Scope : Scope with { ParkId = "bad:park" };
        Mock<IOfflinePackDemandScopeGate> gate = new(MockBehavior.Strict);
        Mock<IOfflinePackDemandApprovalReader> approvals = new(MockBehavior.Strict);
        Mock<IOfflinePackProjectionApprovalReader> exact = new(MockBehavior.Strict);
        Mock<IOfflinePackAdmissionLedger> ledger = new(MockBehavior.Strict);
        Mock<IDurableBackgroundJobRepository> jobs = new(MockBehavior.Strict);
        if (enabled && valid)
        {
            gate.Setup(x => x.IsAllowedAsync(scope, It.IsAny<CancellationToken>())).ReturnsAsync(allowed);
        }
        OfflinePackGenerationPolicy policy = new(enabled);
        OfflinePackAdmissionService admission = new(policy, exact.Object, ledger.Object, jobs.Object,
            new Mock<IOfflinePackGenerationLock>(MockBehavior.Strict).Object);
        OfflinePackDemandAdmissionService service = new(policy, gate.Object, approvals.Object, admission);
        Assert.Null(await service.TryEnqueueAsync(scope, CancellationToken.None));
        approvals.VerifyNoOtherCalls();
        exact.VerifyNoOtherCalls();
        ledger.VerifyNoOtherCalls();
        jobs.VerifyNoOtherCalls();
    }

    [Theory]
    [InlineData("missing")]
    [InlineData("wrong-scope")]
    [InlineData("invalid-revision")]
    [InlineData("withdrawn")]
    public async Task UntrustedResolutionOrSecondGateDenialNeverReserves(string scenario)
    {
        Mock<IOfflinePackDemandScopeGate> gate = new(MockBehavior.Strict);
        Mock<IOfflinePackDemandApprovalReader> approvals = new(MockBehavior.Strict);
        Mock<IOfflinePackProjectionApprovalReader> exact = new(MockBehavior.Strict);
        Mock<IOfflinePackAdmissionLedger> ledger = new(MockBehavior.Strict);
        Mock<IDurableBackgroundJobRepository> jobs = new(MockBehavior.Strict);
        gate.SetupSequence(x => x.IsAllowedAsync(Scope, It.IsAny<CancellationToken>())).ReturnsAsync(true).ReturnsAsync(false);
        OfflinePackBuildRequest? request = scenario switch
        {
            "missing" => null,
            "wrong-scope" => Revision with { Locale = "en" },
            "invalid-revision" => Revision with { RevisionSequence = 0 },
            _ => Revision
        };
        approvals.Setup(x => x.ReadNextApprovedRequestAsync(Scope, It.IsAny<CancellationToken>())).ReturnsAsync(request);
        OfflinePackGenerationPolicy policy = new(true);
        OfflinePackAdmissionService admission = new(policy, exact.Object, ledger.Object, jobs.Object,
            new Mock<IOfflinePackGenerationLock>(MockBehavior.Strict).Object);
        OfflinePackDemandAdmissionService service = new(policy, gate.Object, approvals.Object, admission);
        Assert.Null(await service.TryEnqueueAsync(Scope, CancellationToken.None));
        exact.VerifyNoOtherCalls();
        ledger.VerifyNoOtherCalls();
        jobs.VerifyNoOtherCalls();
    }

    [Fact]
    public async Task ServerChosenRevisionIsReapprovedAndReservedBeforeExactEnqueue()
    {
        Mock<IOfflinePackDemandScopeGate> gate = new(MockBehavior.Strict);
        Mock<IOfflinePackDemandApprovalReader> approvals = new(MockBehavior.Strict);
        Mock<IOfflinePackProjectionApprovalReader> exact = new(MockBehavior.Strict);
        Mock<IOfflinePackAdmissionLedger> ledger = new(MockBehavior.Strict);
        Mock<IDurableBackgroundJobRepository> jobs = new(MockBehavior.Strict);
        List<string> steps = new();
        gate.Setup(x => x.IsAllowedAsync(Scope, It.IsAny<CancellationToken>()))
            .ReturnsAsync(() => { steps.Add("gate"); return true; });
        approvals.Setup(x => x.ReadNextApprovedRequestAsync(Scope, It.IsAny<CancellationToken>()))
            .ReturnsAsync(() => { steps.Add("resolve"); return Revision; });
        OfflinePackBuildInput fixture = OfflinePackBuilderTests.Fixture();
        exact.Setup(x => x.ReadAsync(Revision, It.IsAny<CancellationToken>()))
            .ReturnsAsync(() => { steps.Add("approve"); return new OfflinePackProjectionApproval(
                new string('a',64), fixture.CatalogRightId, fixture.ManifestTemplate, fixture.ValidationContext); });
        ledger.Setup(x => x.TryReserveAsync(Revision, It.IsAny<CancellationToken>()))
            .ReturnsAsync(() => { steps.Add("reserve"); return true; });
        jobs.Setup(x => x.EnqueueExactAsync(It.Is<AmusementPark.Application.Features.BackgroundJobs.Models.EnqueueExactBackgroundJobRequest>(
            r => r.IdempotencyKey == Revision.IdempotencyKey && r.Kind == OfflinePackGenerationJobHandler.Kind),
            It.IsAny<CancellationToken>()))
            .ThrowsAsync(new IOException("synthetic enqueue interruption"));
        OfflinePackGenerationPolicy policy = new(true);
        Mock<IOfflinePackGenerationLock> mutex = new(MockBehavior.Strict);
        mutex.Setup(x => x.TryAcquireAsync(It.IsAny<CancellationToken>()))
            .ReturnsAsync(() => { steps.Add("lock"); return new OfflinePackTestLockHandle(); });
        OfflinePackAdmissionService admission = new(policy, exact.Object, ledger.Object, jobs.Object, mutex.Object);
        OfflinePackDemandAdmissionService service = new(policy, gate.Object, approvals.Object, admission);
        await Assert.ThrowsAsync<IOException>(() => service.TryEnqueueAsync(Scope, CancellationToken.None));
        Assert.Equal(new[] { "gate", "resolve", "gate", "lock", "approve", "reserve" }, steps);
        jobs.Verify(x => x.EnqueueExactAsync(It.IsAny<AmusementPark.Application.Features.BackgroundJobs.Models.EnqueueExactBackgroundJobRequest>(),
            It.IsAny<CancellationToken>()), Times.Once);
    }
}
