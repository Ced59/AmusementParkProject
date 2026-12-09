using AmusementPark.Application.Features.OfflinePacks.Models;

namespace AmusementPark.Application.Features.OfflinePacks.Ports;

/// <summary>Separate deletion identity; only callable under exclusive maintenance and writer fences.
/// Confirm object absence after deletion; uncertainty must leave the reservation intact.</summary>
public interface IOfflinePackCleanupObjectStore
{
    Task ConfirmAbsentAfterDeleteAsync(OfflinePackStorageReservation reservation, CancellationToken cancellationToken);
}
