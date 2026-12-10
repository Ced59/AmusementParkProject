using AmusementPark.Application.Features.OfflinePacks.Models;

namespace AmusementPark.Application.Features.OfflinePacks.Ports;

/// <summary>Only callable under the generation mutex and the exclusive maintenance fence.
/// Read a complete bounded inventory, never a partial page. Release only after confirmed absence.</summary>
public interface IOfflinePackCleanupInventory
{
    Task<IReadOnlyList<OfflinePackPublicationState>> ReadPublicationsAsync(CancellationToken cancellationToken);
    Task<IReadOnlyList<OfflinePackStorageReservation>> ReadReservationsAsync(CancellationToken cancellationToken);
    Task<bool> ReleaseAbsentAsync(OfflinePackStorageReservation reservation, CancellationToken cancellationToken);
}
