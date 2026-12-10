using Apf.Mobile.PackContracts;

namespace AmusementPark.Application.Features.OfflinePacks.Models;

public sealed record OfflinePackChunkArtifact(PackManifestV1ChunksItem Descriptor, byte[] Bytes);
