namespace AmusementPark.Application.Features.OfflinePacks.Models;

/// <summary>Commit marker for a fully uploaded, signed candidate. Never expose without
/// rechecking current public readiness and rights in IMP-016.</summary>
public sealed record OfflinePackPublication(
    OfflinePackBuildRequest Request,
    OfflinePackObjectReference Catalog,
    OfflinePackObjectReference Envelope,
    string PayloadSha256)
{
    public IReadOnlyList<OfflinePackPublishedChunk> AdditionalChunks { get; init; } = Array.Empty<OfflinePackPublishedChunk>();
}
