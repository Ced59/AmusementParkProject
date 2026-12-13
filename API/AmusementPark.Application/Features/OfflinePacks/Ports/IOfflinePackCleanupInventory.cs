using AmusementPark.Application.Features.OfflinePacks.Models;

namespace AmusementPark.Application.Features.OfflinePacks.Ports;

/// <summary>Only callable under the generation mutex and the exclusive maintenance fence.
/// Read a complete bounded inventory, never a partial page. An adapter may omit
/// metadata-only retired identities after validating the full stored state; current
/// and legacy previous object references must remain complete. Release only after confirmed absence.</summary>
public interface IOfflinePackCleanupInventory
{
    Task<IReadOnlyList<OfflinePackPublicationState>> ReadPublicationsAsync(CancellationToken cancellationToken);
    // Same complete scan; retain capacity information without retaining every historical identity.
    Task<OfflinePackEvictionInventorySnapshot> ReadEvictionInventoryAsync(CancellationToken cancellationToken);
    Task<IReadOnlyList<OfflinePackStorageReservation>> ReadReservationsAsync(CancellationToken cancellationToken);
    Task<bool> ReleaseAbsentAsync(OfflinePackStorageReservation reservation, CancellationToken cancellationToken);
}
