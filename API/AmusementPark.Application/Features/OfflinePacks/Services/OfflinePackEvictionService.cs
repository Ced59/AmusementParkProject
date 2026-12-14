using AmusementPark.Application.Features.OfflinePacks.Models;
using AmusementPark.Application.Features.OfflinePacks.Ports;

namespace AmusementPark.Application.Features.OfflinePacks.Services;

/// <summary>One metadata detach at most; no MinIO access or budget release.
/// Not registered or scheduled until independent permissions and live fences are qualified.</summary>
public sealed class OfflinePackEvictionService(
    IOfflinePackMaintenanceFence maintenance,
    IOfflinePackGenerationLock generationLock,
    IOfflinePackCleanupInventory inventory,
    IOfflinePackEvictionPermissionReader permissions,
    IOfflinePackEvictionStore store)
{
    public async Task<bool> TryDetachOneAsync(CancellationToken cancellationToken)
    {
        cancellationToken.ThrowIfCancellationRequested();
        await using IAsyncDisposable? fence = await maintenance.TryEnterAsync(cancellationToken);
        if (fence is null)
        {
            return false;
        }
        await using IAsyncDisposable? mutex = await generationLock.TryAcquireAsync(cancellationToken);
        if (mutex is null)
        {
            return false;
        }
        IReadOnlySet<OfflinePackBuildRequest> permitted = await permissions.ReadPermittedAsync(cancellationToken);
        if (permitted.Count == 0)
        {
            return false;
        }
        OfflinePackEvictionInventorySnapshot snapshot = await inventory.ReadEvictionInventoryAsync(cancellationToken);
        IReadOnlyList<OfflinePackStorageReservation> reservations = await inventory.ReadReservationsAsync(cancellationToken);
        OfflinePackEvictionCandidate? candidate = OfflinePackEvictionPlanner.Select(snapshot.Publications, reservations, permitted, snapshot.FullHistory);
        cancellationToken.ThrowIfCancellationRequested();
        return candidate is not null && await store.TryDetachAsync(candidate, cancellationToken);
    }
}
