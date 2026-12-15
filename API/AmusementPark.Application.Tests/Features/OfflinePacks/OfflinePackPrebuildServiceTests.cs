using System.Text.Json;
using AmusementPark.Application.Features.BackgroundJobs.Models;
using AmusementPark.Application.Features.BackgroundJobs.Ports;
using AmusementPark.Application.Features.OfflinePacks.Models;
using AmusementPark.Application.Features.OfflinePacks.Ports;
using AmusementPark.Application.Features.OfflinePacks.Services;
using Moq;
using Xunit;

namespace AmusementPark.Application.Tests.Features.OfflinePacks;

public sealed class OfflinePackPrebuildServiceTests
{
    [Theory]
    [InlineData("ready")]
    [InlineData("disabled")]
    [InlineData("locale")]
    [InlineData("tier")]
    [InlineData("current")]
    [InlineData("foreign")]
    [InlineData("ineligible")]
    [InlineData("wrong-revision")]
    [InlineData("missing-binding")]
    [InlineData("withdrawn")]
    [InlineData("cancelled")]
    public async Task OnlySchedulesTheApprovedQualifiedRevision(string scenario)
    {
        OfflinePackBuildInput fixture = OfflinePackBuilderTests.Fixture() with
        {
            ProjectionSha256 = new string('a', 64), ApprovalStamp = new string('b', 64)
        };
        OfflinePackBuildRequest request = new(fixture.Park.Id, fixture.ManifestTemplate.RevisionId,
            fixture.ManifestTemplate.RevisionSequence, "fr", "essential");
        OfflinePackDemandRequest scope = new(request.ParkId, scenario == "locale" ? "en" : "fr",
            scenario == "tier" ? "complete" : "essential");
        OfflinePackGenerationPolicy policy = new(scenario != "disabled");
        using CancellationTokenSource stop = new();
        CancellationToken ct = stop.Token;
        Mock<IOfflinePackDemandApprovalReader> reader = new(MockBehavior.Strict);
        Mock<IOfflinePackSource> source = new(MockBehavior.Strict);
        Mock<IOfflinePackProjectionApprovalReader> approvals = new(MockBehavior.Strict);
        Mock<IOfflinePackGenerationLock> mutex = new(MockBehavior.Strict);
        Mock<IOfflinePackAdmissionLedger> ledger = new(MockBehavior.Strict);
        Mock<IDurableBackgroundJobRepository> jobs = new(MockBehavior.Strict);
        if (scenario is not ("disabled" or "locale" or "tier"))
        {
            OfflinePackBuildRequest? candidate = scenario switch
            {
                "current" => null,
                "foreign" => request with { ParkId = "other" },
                "wrong-revision" => request with { RevisionId = "other-revision" },
                _ => request
            };
            reader.Setup(x => x.ReadNextApprovedRequestAsync(scope, ct)).ReturnsAsync(candidate);
            if (candidate is not null && scenario != "foreign")
            {
                OfflinePackBuildInput? snapshot = scenario switch
                {
                    "ineligible" => null,
                    "missing-binding" => fixture with { ApprovalStamp = null },
                    _ => fixture
                };
                source.Setup(x => x.LoadAsync(candidate, ct)).Callback(() =>
                {
                    if (scenario == "cancelled")
                    {
                        stop.Cancel();
                    }
                }).ReturnsAsync(snapshot);
            }
        }
        if (scenario is "ready" or "withdrawn")
        {
            mutex.Setup(x => x.TryAcquireAsync(ct)).ReturnsAsync(new OfflinePackTestLockHandle());
            approvals.Setup(x => x.ReadAsync(request, ct)).ReturnsAsync(scenario == "withdrawn" ? null :
                new OfflinePackProjectionApproval(fixture.ProjectionSha256!, fixture.CatalogRightId,
                    fixture.ManifestTemplate, fixture.ValidationContext));
        }
        if (scenario == "ready")
        {
            ledger.Setup(x => x.TryReserveAsync(request, ct)).ReturnsAsync(true);
            ledger.Setup(x => x.ConfirmEnqueuedAsync(request, ct)).ReturnsAsync(true);
            DateTime now = DateTime.UtcNow;
            DurableBackgroundJob job = new("fixture-job", OfflinePackGenerationJobHandler.Kind, null,
                request.IdempotencyKey, 1, JsonSerializer.SerializeToElement(request), null, null,
                DurableBackgroundJobStatus.Pending, 0, 0, now, null, null, null, now, now, null, null, null);
            jobs.Setup(x => x.EnqueueExactAsync(It.Is<EnqueueExactBackgroundJobRequest>(
                q => q.IdempotencyKey == request.IdempotencyKey), ct)).ReturnsAsync(job);
        }
        OfflinePackAdmissionService admission = new(policy, approvals.Object, ledger.Object, jobs.Object, mutex.Object);
        OfflinePackPrebuildService service = new(policy, scope, reader.Object, source.Object, admission);
        if (scenario == "cancelled")
        {
            await Assert.ThrowsAnyAsync<OperationCanceledException>(() => service.TryScheduleAsync(ct));
        }
        else
        {
            Assert.Equal(scenario == "ready", await service.TryScheduleAsync(ct));
        }
        jobs.Verify(x => x.EnqueueExactAsync(It.IsAny<EnqueueExactBackgroundJobRequest>(), ct),
            scenario == "ready" ? Times.Once() : Times.Never());
    }
}
