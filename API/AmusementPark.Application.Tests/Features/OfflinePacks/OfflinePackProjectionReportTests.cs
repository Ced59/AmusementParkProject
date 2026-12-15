using System.Text.Json;
using AmusementPark.Application.Features.OfflinePacks.Models;
using AmusementPark.Application.Features.OfflinePacks.Ports;
using AmusementPark.Application.Features.OfflinePacks.Services;
using AmusementPark.Core.Domain.Parks;
using Moq;
using Xunit;

namespace AmusementPark.Application.Tests.Features.OfflinePacks;

public sealed class OfflinePackProjectionReportTests
{
    private static OfflinePackCatalogProjection Projection(string name, string parkId = "park") =>
        new(new Park { Id = parkId, Name = name, IsVisible = true, Status = ParkStatus.Operating },
            Array.Empty<OfflinePackZoneRecord>(), Array.Empty<OfflinePackItemRecord>(), Array.Empty<OfflinePackPointRecord>());

    [Fact]
    public async Task StableReadBindsCanonicalFingerprintWithoutPublishingDataOrApproval()
    {
        OfflinePackCatalogProjection input = Projection("Synthetic park");
        Mock<IOfflinePackCatalogReader> reader = new(MockBehavior.Strict);
        reader.Setup(x => x.ReadAsync("park", "fr", CancellationToken.None)).ReturnsAsync(input);
        string? result = await new OfflinePackProjectionReport(reader.Object).InspectAsync("park", CancellationToken.None);
        using JsonDocument document = JsonDocument.Parse(Assert.IsType<string>(result));
        JsonElement root = document.RootElement;
        Assert.Equal(OfflinePackProjectionCodec.Fingerprint(input), root.GetProperty("projectionSha256").GetString());
        Assert.Equal("essential", root.GetProperty("tier").GetString());
        Assert.False(root.TryGetProperty("approved", out _));
        Assert.DoesNotContain("Synthetic park", result!);
        reader.Verify(x => x.ReadAsync("park", "fr", CancellationToken.None), Times.Exactly(2));
    }

    [Fact]
    public async Task FailClosedOnDriftForeignOrUnavailableDataAndCancellation()
    {
        Mock<IOfflinePackCatalogReader> reader = new(MockBehavior.Strict);
        reader.SetupSequence(x => x.ReadAsync("park", "fr", CancellationToken.None))
            .ReturnsAsync(Projection("First"))
            .ReturnsAsync(Projection("Second"))
            .ReturnsAsync(Projection("First", "other"))
            .ReturnsAsync((OfflinePackCatalogProjection?)null);
        OfflinePackProjectionReport service = new(reader.Object);
        Assert.Null(await service.InspectAsync("../park", CancellationToken.None));
        Assert.Null(await service.InspectAsync("park", CancellationToken.None));
        Assert.Null(await service.InspectAsync("park", CancellationToken.None));
        Assert.Null(await service.InspectAsync("park", CancellationToken.None));
        await Assert.ThrowsAnyAsync<OperationCanceledException>(() => service.InspectAsync("park", new CancellationToken(true)));
        reader.Verify(x => x.ReadAsync("park", "fr", CancellationToken.None), Times.Exactly(4));
    }
}
