namespace AmusementPark.Application.Features.OfflinePacks.Models;

/// <summary>Exact current identity and estimated exclusive storage. Not permission to detach or delete.</summary>
public sealed record OfflinePackEvictionCandidate(OfflinePackBuildRequest Request, string EnvelopeSha256,
    long ReclaimableBytes, int ReclaimableObjects);
