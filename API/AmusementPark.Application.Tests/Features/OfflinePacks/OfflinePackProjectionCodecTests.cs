using System.Text.Json;
using AmusementPark.Application.Features.OfflinePacks.Models;
using AmusementPark.Application.Features.OfflinePacks.Services;
using AmusementPark.Core.Domain.Parks;
using Xunit;

namespace AmusementPark.Application.Tests.Features.OfflinePacks;

public sealed class OfflinePackProjectionCodecTests
{
    [Fact]
    public void FingerprintIsOrderIndependentAndChangesWithContent()
    {
        OfflinePackCatalogProjection p = Fixture();
        OfflinePackCatalogProjection reversed = p with { Zones = p.Zones.Reverse().ToArray() };
        Assert.Equal(OfflinePackProjectionCodec.Fingerprint(p), OfflinePackProjectionCodec.Fingerprint(reversed));
        Assert.NotEqual(OfflinePackProjectionCodec.Fingerprint(p),
            OfflinePackProjectionCodec.Fingerprint(p with { Items = new[] { p.Items[0] with { Name = "Changed" } } }));
        IReadOnlyDictionary<string, byte[]> bytes = OfflinePackProjectionCodec.Encode(p);
        using JsonDocument items = JsonDocument.Parse(bytes["items"]);
        Assert.Equal(5, items.RootElement[0].EnumerateObject().Count());
        Assert.False(items.RootElement[0].TryGetProperty("adminReviewStatus", out _));
    }

    [Fact]
    public void RejectsUnknownReferencesDuplicateIdsInvalidPointsAndLimits()
    {
        OfflinePackCatalogProjection p = Fixture();
        Assert.Throws<FormatException>(() => OfflinePackProjectionCodec.Encode(p with
        { Items = new[] { p.Items[0] with { ZoneId = "hidden" } } }));
        Assert.Throws<FormatException>(() => OfflinePackProjectionCodec.Encode(p with
        { Zones = new[] { p.Zones[0], p.Zones[0] } }));
        Assert.Throws<FormatException>(() => OfflinePackProjectionCodec.Encode(p with
        { Points = new[] { p.Points[0] with { LatitudeE6 = 91_000_000 } } }));
        // (0,0) is an absent coordinate (IMP-002), not a position in the Gulf of Guinea.
        Assert.Throws<FormatException>(() => OfflinePackProjectionCodec.Encode(p with
        { Points = new[] { p.Points[0] with { LatitudeE6 = 0, LongitudeE6 = 0 } } }));
        // A single zero axis stays a valid coordinate.
        OfflinePackProjectionCodec.Encode(p with
        { Points = new[] { p.Points[0] with { LatitudeE6 = 0 } } });
        Assert.Throws<FormatException>(() => OfflinePackProjectionCodec.Encode(p with
        { Zones = Enumerable.Repeat(p.Zones[0], 257).ToArray() }));
        p.Park.IsVisible = false;
        Assert.Throws<FormatException>(() => OfflinePackProjectionCodec.Encode(p));
    }

    internal static OfflinePackCatalogProjection Fixture()
    {
        Park park = OfflinePackBuilderTests.Fixture().Park;
        return new(park, new[] { new OfflinePackZoneRecord("z2", "Zone 2", 2), new OfflinePackZoneRecord("z1", "Zone 1", 1) },
            new[] { new OfflinePackItemRecord("item1", "Ride", "z1", ParkItemCategory.Attraction.ToString(), ParkItemType.Other.ToString()) },
            new[] { new OfflinePackPointRecord("item", "item1", "entrance", 50_123_456, 3_123_456) });
    }
}
