using AmusementPark.Application.Features.OfflinePacks.Models;

namespace AmusementPark.Application.Features.OfflinePacks.Ports;

/// <summary>Persistent bounded pilot reservation. Reservations are intentionally not recycled
/// until safe retention/cleanup has been qualified. Exact replays reuse their reservation.</summary>
public interface IOfflinePackAdmissionLedger
{
    Task<bool> TryReserveAsync(OfflinePackBuildRequest request, CancellationToken cancellationToken);
    Task<bool> IsReservedAsync(OfflinePackBuildRequest request, CancellationToken cancellationToken);
}
