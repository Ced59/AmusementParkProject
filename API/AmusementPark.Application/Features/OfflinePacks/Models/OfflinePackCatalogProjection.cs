using AmusementPark.Core.Domain.Parks;

namespace AmusementPark.Application.Features.OfflinePacks.Models;

/// <summary>Bounded, explicit public field projection. Not a rights approval or a published revision.</summary>
public sealed record OfflinePackCatalogProjection(
    Park Park,
    IReadOnlyList<OfflinePackZoneRecord> Zones,
    IReadOnlyList<OfflinePackItemRecord> Items,
    IReadOnlyList<OfflinePackPointRecord> Points);
