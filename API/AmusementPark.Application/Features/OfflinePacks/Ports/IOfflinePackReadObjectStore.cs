using AmusementPark.Application.Features.OfflinePacks.Models;

namespace AmusementPark.Application.Features.OfflinePacks.Ports;

/// <summary>Private GET-only storage. Accepts only a reference resolved from a server-side
/// current pointer and its signed descriptor; never a client-provided object key.
/// A returned buffer contains the exact verified bytes, bounded to one pack object.</summary>
public interface IOfflinePackReadObjectStore
{
    Task<byte[]?> ReadVerifiedAsync(OfflinePackObjectReference reference, string contentType,
        CancellationToken cancellationToken);
}
