namespace AmusementPark.Application.Features.OfflinePacks.Models;

/// <summary>Complete active object references plus the exact current identities
/// whose validated retired history is already full. The full identities are
/// ineligible for eviction but their object references remain protected.</summary>
public sealed record OfflinePackEvictionInventorySnapshot(
    IReadOnlyList<OfflinePackPublicationState> Publications,
    IReadOnlySet<OfflinePackBuildRequest> FullHistory);
