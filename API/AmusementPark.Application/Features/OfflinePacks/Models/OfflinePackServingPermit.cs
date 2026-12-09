namespace AmusementPark.Application.Features.OfflinePacks.Models;

/// <summary>Independent exact-revision serving permit bound to a frozen source epoch.
/// The operator must establish the actual writer interlock before opening admission.</summary>
public sealed record OfflinePackServingPermit(long SourceEpoch, DateTimeOffset ExpiresAtUtc);
