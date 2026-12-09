namespace AmusementPark.Application.Features.OfflinePacks.Models;

/// <summary>Integer microdegrees avoid locale-dependent formatting and non-finite floating values.</summary>
public sealed record OfflinePackPointRecord(string EntityKind, string EntityId, string Kind, long LatitudeE6, long LongitudeE6);
