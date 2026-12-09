namespace AmusementPark.Application.Features.OfflinePacks.Models;

/// <summary>Exact already-published APF media bytes, not a URL or an original upload.</summary>
public sealed record OfflinePackMediaAsset(
    string PublicId, string Path, string Role, string ContentType, string Attribution, byte[] Bytes);
