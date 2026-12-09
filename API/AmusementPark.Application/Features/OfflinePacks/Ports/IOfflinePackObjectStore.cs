using AmusementPark.Application.Features.OfflinePacks.Models;

namespace AmusementPark.Application.Features.OfflinePacks.Ports;

/// <summary>Store exact bytes by hash in private storage, verify existing/new object
/// before returning; do not overwrite different content or return public URLs.</summary>
public interface IOfflinePackObjectStore
{
    Task<OfflinePackObjectReference> PutVerifiedAsync(ReadOnlyMemory<byte> bytes, string contentType,
        CancellationToken cancellationToken);
}
