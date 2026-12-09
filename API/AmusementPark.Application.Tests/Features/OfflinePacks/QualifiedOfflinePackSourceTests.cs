using Apf.Mobile.PackContracts;
using AmusementPark.Application.Features.OfflinePacks.Models;
using AmusementPark.Application.Features.OfflinePacks.Ports;
using AmusementPark.Application.Features.OfflinePacks.Services;
using Moq;
using Xunit;

namespace AmusementPark.Application.Tests.Features.OfflinePacks;

public sealed class QualifiedOfflinePackSourceTests
{
    [Fact]
    public async Task ExactApprovalRequiredAndWithdrawalOrChangedProjectionRejected()
    {
        OfflinePackCatalogProjection p = OfflinePackProjectionCodecTests.Fixture();
        OfflinePackBuildInput fixture = OfflinePackBuilderTests.Fixture();
        OfflinePackBuildRequest request = new OfflinePackBuildRequest("fixture-park", "fixture-r1", 1, "fr", "essential");
        OfflinePackProjectionApproval approval = new OfflinePackProjectionApproval(OfflinePackProjectionCodec.Fingerprint(p),
            fixture.CatalogRightId, fixture.ManifestTemplate, fixture.ValidationContext);
        Mock<IOfflinePackCatalogReader> reader = new Mock<IOfflinePackCatalogReader>();
        Mock<IOfflinePackProjectionApprovalReader> approvals = new Mock<IOfflinePackProjectionApprovalReader>();
        reader.Setup(x => x.ReadAsync(request.ParkId, request.Locale, It.IsAny<CancellationToken>())).ReturnsAsync(p);
        approvals.Setup(x => x.ReadAsync(request, It.IsAny<CancellationToken>())).ReturnsAsync(approval);
        QualifiedOfflinePackSource source = new QualifiedOfflinePackSource(reader.Object, approvals.Object);
        OfflinePackBuildInput loaded = Assert.IsType<OfflinePackBuildInput>(await source.LoadAsync(request, CancellationToken.None));
        PackManifestV1 expected = new OfflinePackBuilder().Build(loaded, CancellationToken.None).Manifest;
        Assert.NotNull(await source.RevalidateAsync(request, loaded.ApprovalStamp, expected, CancellationToken.None));
        reader.Setup(x => x.ReadAsync(request.ParkId, request.Locale, It.IsAny<CancellationToken>()))
            .ReturnsAsync((OfflinePackCatalogProjection?)null);
        Assert.Null(await source.LoadAsync(request, CancellationToken.None));
        Assert.Null(await source.RevalidateAsync(request, loaded.ApprovalStamp, expected, CancellationToken.None));
        reader.Setup(x => x.ReadAsync(request.ParkId, request.Locale, It.IsAny<CancellationToken>())).ReturnsAsync(p);
        p.Park.Name = "Edited";
        Assert.Null(await source.RevalidateAsync(request, loaded.ApprovalStamp, expected, CancellationToken.None));
        p.Park.Name = "Parc synthétique";
        approvals.Setup(x => x.ReadAsync(request, It.IsAny<CancellationToken>())).ReturnsAsync((OfflinePackProjectionApproval?)null);
        Assert.Null(await source.RevalidateAsync(request, loaded.ApprovalStamp, expected, CancellationToken.None));
    }
}
