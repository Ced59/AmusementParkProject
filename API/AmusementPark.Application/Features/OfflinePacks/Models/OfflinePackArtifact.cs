using Apf.Mobile.PackContracts;

namespace AmusementPark.Application.Features.OfflinePacks.Models;

/// <summary>Bounded, unsigned candidate. Not published or safe to advertise as available.</summary>
public sealed record OfflinePackArtifact(
    PackManifestV1 Manifest,
    byte[] ManifestPayload,
    byte[] CatalogChunk)
{
    public IReadOnlyList<OfflinePackChunkArtifact> AdditionalChunks { get; init; } = Array.Empty<OfflinePackChunkArtifact>();
}
