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
        var request = new OfflinePackBuildRequest("fixture-park", "fixture-r1", 1, "fr", "essential");
        var approvals = new Mock<IOfflinePackProjectionApprovalReader>(MockBehavior.Strict);
        var ledger = new Mock<IOfflinePackAdmissionLedger>(MockBehavior.Strict);
        var jobs = new Mock<IDurableBackgroundJobRepository>(MockBehavior.Strict);
        var fixture = OfflinePackBuilderTests.Fixture();
        if (enabled)
            approvals.Setup(x => x.ReadAsync(request, It.IsAny<CancellationToken>())).ReturnsAsync(approved
                ? new OfflinePackProjectionApproval(new string('a',64), fixture.CatalogRightId, fixture.ManifestTemplate, fixture.ValidationContext)
                : null);
        if (enabled && approved)
            ledger.Setup(x => x.TryReserveAsync(request, It.IsAny<CancellationToken>())).ReturnsAsync(false);
        var service = new OfflinePackAdmissionService(new(enabled), approvals.Object, ledger.Object, jobs.Object);
        Assert.Null(await service.TryEnqueueAsync(request, CancellationToken.None));
        jobs.VerifyNoOtherCalls();
    }

    [Fact]
    public async Task InterruptedEnqueueReusesSameReservationAndDurableIdentity()
    {
        var request = new OfflinePackBuildRequest("fixture-park", "fixture-r1", 1, "fr", "essential");
        var fixture = OfflinePackBuilderTests.Fixture();
        var approvals = new Mock<IOfflinePackProjectionApprovalReader>();
        approvals.Setup(x => x.ReadAsync(request, It.IsAny<CancellationToken>())).ReturnsAsync(
            new OfflinePackProjectionApproval(new string('a',64), fixture.CatalogRightId, fixture.ManifestTemplate, fixture.ValidationContext));
        var ledger = new Mock<IOfflinePackAdmissionLedger>();
        ledger.Setup(x => x.TryReserveAsync(request, It.IsAny<CancellationToken>())).ReturnsAsync(true);
        var jobs = new Mock<IDurableBackgroundJobRepository>();
        var requests = new List<EnqueueExactBackgroundJobRequest>();
        jobs.Setup(x => x.EnqueueExactAsync(It.IsAny<EnqueueExactBackgroundJobRequest>(), It.IsAny<CancellationToken>()))
            .Returns((EnqueueExactBackgroundJobRequest queued, CancellationToken _) =>
            {
                requests.Add(queued);
                return Task.FromException<DurableBackgroundJob>(new IOException("synthetic outage"));
            });
        var service = new OfflinePackAdmissionService(new(true), approvals.Object, ledger.Object, jobs.Object);
        await Assert.ThrowsAsync<IOException>(() => service.TryEnqueueAsync(request, CancellationToken.None));
        await Assert.ThrowsAsync<IOException>(() => service.TryEnqueueAsync(request, CancellationToken.None));
        Assert.Equal(2, requests.Count);
        Assert.All(requests, x => Assert.Equal(request.IdempotencyKey, x.IdempotencyKey));
        Assert.Equal(requests[0].Payload.GetRawText(), requests[1].Payload.GetRawText());
        Assert.NotEqual(request.IdempotencyKey, (request with { Locale = "en" }).IdempotencyKey);
    }
}
