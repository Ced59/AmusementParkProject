namespace AmusementPark.Application.Features.OfflinePacks.Models;

/// <summary>Durable metadata-only scope after an explicitly permitted eviction.
/// No object reference or serving authorization survives the detach.</summary>
public sealed record OfflinePackDetachedPublication(
    OfflinePackBuildRequest LastRequest, IReadOnlyList<OfflinePackRetiredRevision> Retired);
