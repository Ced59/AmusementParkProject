using AmusementPark.Application.Features.OfflinePacks.Models;

namespace AmusementPark.Application.Features.OfflinePacks.Ports;

/// <summary>Metadata-only atomic detach under the exclusive reader maintenance fence
/// and generation mutex. The candidate must come from the complete fenced inventory
/// and independent policy. Does not delete objects or release storage reservations.</summary>
public interface IOfflinePackEvictionStore
{
    Task<bool> TryDetachAsync(OfflinePackEvictionCandidate candidate, CancellationToken cancellationToken);
}
