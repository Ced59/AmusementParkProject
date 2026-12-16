using AmusementPark.Application.Features.OfflinePacks.Models;
using AmusementPark.Application.Features.OfflinePacks.Ports;
using AmusementPark.Application.Features.OfflinePacks.Services;
using AmusementPark.Core.Domain.Parks;
using AmusementPark.Infrastructure.Configuration.Mongo;
using AmusementPark.Infrastructure.Persistence.Mongo.Documents.Parks;
using AmusementPark.Infrastructure.Persistence.Mongo.Documents.Common;
using MongoDB.Driver;

namespace AmusementPark.Infrastructure.Persistence.Mongo.Repositories;

/// <summary>Three bounded projected reads, no per-item queries or full catalogue export.
/// Not a multi-document snapshot; qualification binds the exact resulting projection to an
/// independently approved fingerprint and repeats it before publication.</summary>
public sealed class OfflinePackCatalogReader(IMongoDatabase database, MongoDbSettings settings) : IOfflinePackCatalogReader
{
    public async Task<OfflinePackCatalogProjection?> ReadAsync(string parkId, string locale, CancellationToken cancellationToken)
    {
        if (locale is not ("fr" or "en" or "de" or "es" or "it" or "nl" or "pl" or "pt"))
        {
            return null;
        }
        IMongoCollection<ParkDocument> parks = database.GetCollection<ParkDocument>(settings.ParksCollectionName);
        ParkDocument? parkDoc = await parks.Find(x => x.Id == parkId && x.IsVisible
                && x.AdminReviewStatus != AdminReviewStatus.NotRelevant && x.Status == ParkStatus.Operating)
            .Project<ParkDocument>(Builders<ParkDocument>.Projection
                .Include(x => x.Id).Include(x => x.Name).Include(x => x.IsVisible)
                .Include(x => x.AdminReviewStatus).Include(x => x.Status)
                .Include(x => x.Latitude).Include(x => x.Longitude))
            .FirstOrDefaultAsync(cancellationToken);
        if (parkDoc is null)
        {
            return null;
        }
        Park park = new Park { Id = parkDoc.Id, Name = parkDoc.Name, IsVisible = parkDoc.IsVisible,
            AdminReviewStatus = parkDoc.AdminReviewStatus, Status = parkDoc.Status };
        if (!park.IsPubliclyDiscoverable())
        {
            return null;
        }

        IMongoCollection<ParkZoneDocument> zoneCollection = database.GetCollection<ParkZoneDocument>(settings.ParkZonesCollectionName);
        List<ParkZoneDocument> zones = await zoneCollection.Find(x => x.ParkId == parkId && x.IsVisible)
            .Project<ParkZoneDocument>(Builders<ParkZoneDocument>.Projection
                .Include(x => x.Id).Include(x => x.SortOrder).Include(x => x.Latitude).Include(x => x.Longitude)
                .ElemMatch(x => x.Names, n => n.LanguageCode == locale))
            .SortBy(x => x.Id).Limit(OfflinePackProjectionCodec.MaximumZones + 1).ToListAsync(cancellationToken);
        if (zones.Count > OfflinePackProjectionCodec.MaximumZones)
        {
            throw new FormatException("projection_zones");
        }
        List<OfflinePackZoneRecord> zoneRecords = new List<OfflinePackZoneRecord>(zones.Count);
        List<OfflinePackPointRecord> points = new List<OfflinePackPointRecord>();
        AddPoint(points, "park", parkId, "position", parkDoc.Latitude, parkDoc.Longitude);
        foreach (ParkZoneDocument zone in zones)
        {
            cancellationToken.ThrowIfCancellationRequested();
            string? name = zone.Names.SingleOrDefault()?.Value;
            // Do not infer the language of the legacy name or fall back silently.
            if (string.IsNullOrWhiteSpace(name))
            {
                return null;
            }
            zoneRecords.Add(new(zone.Id, name, zone.SortOrder));
            AddPoint(points, "zone", zone.Id, "position", zone.Latitude, zone.Longitude);
        }
        HashSet<string> zoneIds = zoneRecords.Select(x => x.Id).ToHashSet(StringComparer.Ordinal);
        IMongoCollection<ParkItemDocument> itemCollection = database.GetCollection<ParkItemDocument>(settings.ParkItemsCollectionName);
        List<ParkItemDocument> items = await itemCollection.Find(x => x.ParkId == parkId && x.IsVisible
                && x.AdminReviewStatus != AdminReviewStatus.NotRelevant)
            .Project<ParkItemDocument>(Builders<ParkItemDocument>.Projection
                .Include(x => x.Id).Include(x => x.ZoneId).Include(x => x.Name)
                .Include(x => x.Category).Include(x => x.Type)
                .Include(x => x.Latitude).Include(x => x.Longitude)
                .Include("attractionDetails.status").Include(x => x.AttractionLocations))
            .SortBy(x => x.Id).Limit(OfflinePackProjectionCodec.MaximumItems + 1).ToListAsync(cancellationToken);
        if (items.Count > OfflinePackProjectionCodec.MaximumItems)
        {
            throw new FormatException("projection_items");
        }
        List<OfflinePackItemRecord> itemRecords = new List<OfflinePackItemRecord>(items.Count);
        foreach (ParkItemDocument item in items)
        {
            cancellationToken.ThrowIfCancellationRequested();
            string? status = item.AttractionDetails?.Status;
            if (item.Category == ParkItemCategory.Attraction
                ? !ParkItemStatusNormalizer.IsOperating(status)
                : ParkItemStatusNormalizer.IsClosedForPublicBrowsing(status))
            {
                continue;
            }
            // A hidden or absent zone must never be disclosed via a child reference.
            string? zoneId = item.ZoneId is not null && zoneIds.Contains(item.ZoneId) ? item.ZoneId : null;
            itemRecords.Add(new(item.Id, item.Name, zoneId, item.Category.ToString(), item.Type.ToString()));
            AddPoint(points, "item", item.Id, "position", item.Latitude, item.Longitude);
            AttractionLocationsDocument? locations = item.AttractionLocations;
            if (locations is null)
            {
                continue;
            }
            AddPoint(points, "item", item.Id, "entrance", locations.Entrance);
            AddPoint(points, "item", item.Id, "exit", locations.Exit);
            AddPoint(points, "item", item.Id, "fastPassEntrance", locations.FastPassEntrance);
            AddPoint(points, "item", item.Id, "reducedMobilityEntrance", locations.ReducedMobilityEntrance);
        }
        return new(park, zoneRecords, itemRecords, points);
    }

    private static void AddPoint(List<OfflinePackPointRecord> points, string entity, string id, string kind, GeoPointDocument? point)
        => AddPoint(points, entity, id, kind, point?.Latitude, point?.Longitude);

    private static void AddPoint(List<OfflinePackPointRecord> points, string entity, string id, string kind, double? latitude, double? longitude)
    {
        if (latitude is not double lat || longitude is not double lon || !double.IsFinite(lat) || !double.IsFinite(lon)
            || lat is < -90 or > 90 || lon is < -180 or > 180)
        {
            return;
        }
        long latitudeE6 = (long)Math.Round(lat * 1_000_000, MidpointRounding.AwayFromZero);
        long longitudeE6 = (long)Math.Round(lon * 1_000_000, MidpointRounding.AwayFromZero);
        // (0,0) is the catalogue's absent-coordinate sentinel, not a real position
        // (IMP-002 audit definition of a valid point): omit it like any invalid
        // point so it can never enter an approved fingerprint.
        if (latitudeE6 == 0 && longitudeE6 == 0)
        {
            return;
        }
        points.Add(new(entity, id, kind, latitudeE6, longitudeE6));
    }
}
