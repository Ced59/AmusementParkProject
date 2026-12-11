using AmusementPark.Application.Features.OfflinePacks.Models;

namespace AmusementPark.Application.Features.OfflinePacks.Ports;

/// <summary>Persistent bounded generation reservations. Exact pending replays reuse their slot.
/// Only confirmed committed identities may be released, under the global generation mutex.</summary>
public interface IOfflinePackAdmissionLedger
{
    Task<bool> TryReserveAsync(OfflinePackBuildRequest request, CancellationToken cancellationToken);
    Task<bool> IsReservedAsync(OfflinePackBuildRequest request, CancellationToken cancellationToken);

    /// <summary>Caller must hold the global generation mutex. Revalidate exact durable
    /// publication proof before releasing; already absent is success only with that proof.</summary>
    Task<bool> ReleaseCommittedAsync(OfflinePackBuildRequest request, CancellationToken cancellationToken);
}
