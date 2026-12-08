namespace AmusementPark.Application.Features.OfflinePacks.Models;

/// <summary>Commit marker for a fully uploaded, signed candidate. Never expose without
/// rechecking current public readiness and rights in IMP-016.</summary>
public sealed record OfflinePackPublication(
    OfflinePackBuildRequest Request,
    OfflinePackObjectReference Catalog,
    OfflinePackObjectReference Envelope,
    string PayloadSha256)
{
    // Legacy pointers may lack the binding. They are retained for inventory only;
    // new commits require both digests and future serving must reject missing evidence.
    public string? ProjectionSha256 { get; init; }
    public string? ApprovalStamp { get; init; }
    public IReadOnlyList<OfflinePackPublishedChunk> AdditionalChunks { get; init; } = Array.Empty<OfflinePackPublishedChunk>();
}
