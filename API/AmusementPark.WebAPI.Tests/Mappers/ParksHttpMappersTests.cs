using System;
using System.Collections.Generic;
using System.Linq;
using AmusementPark.Application.Features.Parks.Results;
using AmusementPark.Application.Features.ParkZones.Results;
using AmusementPark.Core.Domain.Parks;
using AmusementPark.WebAPI.Contracts.Parks;
using AmusementPark.WebAPI.Contracts.ParkZones;
using AmusementPark.WebAPI.Mappers;
using Xunit;

namespace AmusementPark.WebAPI.Tests.Mappers;

public sealed class ParksHttpMappersTests
{
    [Theory]
    [InlineData(true)]
    [InlineData(false)]
    public void ToDetailSummaryHttp_ShouldPreservePublicHistoryAvailability(bool available)
    {
        ParkDetailSummaryResult result = new ParkDetailSummaryResult
        {
            Park = new Park { Id = "park-1", Name = "Example Park", IsVisible = true },
            HasPublicHistory = available
        };

        ParkDetailSummaryDto dto = result.ToDetailSummaryHttp();

        Assert.Equal(available, dto.HasPublicHistory);
    }

    [Theory]
    [InlineData(ParkStatus.Operating, ParkStatusDto.Operating)]
    [InlineData(ParkStatus.ClosedDefinitively, ParkStatusDto.ClosedDefinitively)]
    [InlineData(ParkStatus.Planned, ParkStatusDto.Planned)]
    [InlineData(ParkStatus.UnderConstruction, ParkStatusDto.UnderConstruction)]
    [InlineData(ParkStatus.TemporarilyClosed, ParkStatusDto.TemporarilyClosed)]
    [InlineData(ParkStatus.Cancelled, ParkStatusDto.Cancelled)]
    public void ParkStatusMappings_ShouldRoundTripEveryCanonicalValue(ParkStatus domainStatus, ParkStatusDto dtoStatus)
    {
        ParkDto dto = new Park { Status = domainStatus }.ToHttp();
        Park mappedBack = new ParkUpdateDto { Status = dtoStatus }.ToDomain();

        Assert.Equal(dtoStatus, dto.Status);
        Assert.Equal(domainStatus, mappedBack.Status);
    }

    [Fact]
    public void ToMapPointHttp_ShouldExposeLifecycleStatus()
    {
        ParkMapPointDto dto = new Park
        {
            Id = "park-1",
            Name = "Future Park",
            Status = ParkStatus.UnderConstruction,
        }.ToMapPointHttp();

        Assert.Equal(ParkStatusDto.UnderConstruction, dto.Status);
    }

    [Fact]
    public void ToHttp_WhenOfficialMapIsStored_ShouldExposePublicFileRouteWithoutStorageKey()
    {
        ParkMapItemsResult result = new ParkMapItemsResult
        {
            Park = new Park { Id = "park-one", Name = "Map Park", IsVisible = true },
            OfficialMaps = new[]
            {
                new ParkOfficialMap
                {
                    Id = "map-2026",
                    Year = 2026,
                    Format = ParkOfficialMapFormat.Pdf,
                    StorageKey = "official-maps/park-one/map-2026.pdf",
                    OriginalFileName = "plan.pdf",
                    ContentType = "application/pdf",
                    SizeInBytes = 1024,
                    IsVisible = true,
                },
            },
        };

        ParkMapItemsDto dto = result.ToMapItemsHttp();

        ParkOfficialMapDto officialMap = Assert.Single(dto.OfficialMaps);
        Assert.Equal("parks/park-one/official-maps/map-2026/file", officialMap.DocumentUrl);
        Assert.True(officialMap.IsVisible);
        Assert.DoesNotContain("map-2026.pdf", officialMap.DocumentUrl);
    }

    [Fact]
    public void ToHttp_WhenExplorerHasZones_ShouldKeepCountsAndUnassignedBucket()
    {
        ParkExplorerResult result = new()
        {
            ParkId = "park-1",
            Zones =
            [
                new ParkZone { Id = "zone-b", Name = "Zone B", SortOrder = 2 },
                new ParkZone { Id = "zone-a", Name = "Zone A", SortOrder = 1 },
            ],
            Items =
            [
                CreateItem("zone-a", ParkItemCategory.Attraction, ParkItemType.RollerCoaster),
                CreateItem("zone-a", ParkItemCategory.Restaurant, ParkItemType.Restaurant),
                CreateItem("zone-b", ParkItemCategory.Attraction, ParkItemType.DarkRide),
                CreateItem(null, ParkItemCategory.Service, ParkItemType.Toilets),
                CreateItem(" ", ParkItemCategory.Shop, ParkItemType.Shop),
            ],
        };

        ParkExplorerDto dto = result.ToHttp();

        Assert.Equal("park-1", dto.ParkId);
        Assert.True(dto.HasZones);
        Assert.Equal(5, dto.Overview.TotalItems);
        AssertCountKeys(dto.Overview.CountsByCategory, "Attraction", "Restaurant", "Service", "Shop");
        Assert.Collection(
            dto.Zones,
            zone =>
            {
                Assert.Equal("zone-a", zone.Id);
                Assert.Equal(2, zone.TotalItems);
                AssertCountKeys(zone.CountsByCategory, "Attraction", "Restaurant");
                AssertCountKeys(zone.CountsByType, "Restaurant", "RollerCoaster");
            },
            zone =>
            {
                Assert.Equal("zone-b", zone.Id);
                Assert.Equal(1, zone.TotalItems);
                AssertCountKeys(zone.CountsByCategory, "Attraction");
                AssertCountKeys(zone.CountsByType, "DarkRide");
            });
        Assert.NotNull(dto.Unassigned);
        Assert.Equal(2, dto.Unassigned.TotalItems);
        AssertCountKeys(dto.Unassigned.CountsByCategory, "Service", "Shop");
    }

    [Fact]
    public void ToHttp_WhenExplorerHasNoZonesAndNoUnassignedItems_ShouldReuseOverviewAsUnassignedBucket()
    {
        ParkExplorerResult result = new()
        {
            ParkId = "park-1",
            Items =
            [
                CreateItem("missing-zone", ParkItemCategory.Attraction, ParkItemType.FlatRide),
            ],
        };

        ParkExplorerDto dto = result.ToHttp();

        Assert.False(dto.HasZones);
        Assert.Same(dto.Overview, dto.Unassigned);
        Assert.Equal(1, dto.Unassigned?.TotalItems);
    }

    [Fact]
    public void ToHttp_WhenListResultHasCountsByCategory_ShouldExposeOrderedPositiveCounts()
    {
        ParkListResult result = new ParkListResult
        {
            Park = new Park { Id = "park-1", Name = "Example Park", IsVisible = true },
            CountsByCategory = new Dictionary<ParkItemCategory, int>
            {
                [ParkItemCategory.Service] = 3,
                [ParkItemCategory.Attraction] = 26,
                [ParkItemCategory.Restaurant] = 0,
                [ParkItemCategory.Hotel] = 2,
            },
        };

        ParkDto dto = result.ToHttp();

        Assert.NotNull(dto.CountsByCategory);
        Assert.Equal(
            new List<string> { "Attraction", "Hotel", "Service" },
            dto.CountsByCategory!.Select(static count => count.Category).ToList());
        Assert.Equal(
            new List<int> { 26, 2, 3 },
            dto.CountsByCategory.Select(static count => count.Count).ToList());
    }

    [Fact]
    public void ToHttp_WhenListResultHasNoCountsByCategory_ShouldLeaveDtoCountsNull()
    {
        ParkListResult result = new ParkListResult
        {
            Park = new Park { Id = "park-1", Name = "Example Park", IsVisible = true },
        };

        ParkDto dto = result.ToHttp();

        Assert.Null(dto.CountsByCategory);
    }

    private static ParkItem CreateItem(string? zoneId, ParkItemCategory category, ParkItemType type)
    {
        return new ParkItem
        {
            ParkId = "park-1",
            ZoneId = zoneId,
            Name = Guid.NewGuid().ToString("N"),
            Category = category,
            Type = type,
        };
    }

    private static void AssertCountKeys(IReadOnlyCollection<ParkZoneSummaryCountDto> counts, params string[] keys)
    {
        Assert.Equal(keys, counts.Select(static count => count.Key).ToArray());
    }
}
