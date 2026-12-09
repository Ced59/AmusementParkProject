using AmusementPark.Application.Features.OfflinePacks.Models;
using AmusementPark.Application.Features.OfflinePacks.Ports;

namespace AmusementPark.Application.Features.OfflinePacks.Services;

/// <summary>Explicit, bounded maintenance only; not a background timer or request path.
/// Requires independently established reader exclusion and the same global writer mutex.</summary>
public sealed class OfflinePackCleanupService(
    IOfflinePackMaintenanceFence maintenance,
    IOfflinePackGenerationLock generationLock,
    IOfflinePackCleanupInventory inventory,
    IOfflinePackCleanupObjectStore objects)
{
    public async Task<int> RunBatchAsync(CancellationToken cancellationToken)
    {
        cancellationToken.ThrowIfCancellationRequested();
        await using IAsyncDisposable? fence = await maintenance.TryEnterAsync(cancellationToken);
        if (fence is null)
        {
            return 0;
        }
        await using IAsyncDisposable? mutex = await generationLock.TryAcquireAsync(cancellationToken);
        if (mutex is null)
        {
            return 0;
        }
        IReadOnlyList<OfflinePackPublicationState> states = await inventory.ReadPublicationsAsync(cancellationToken);
        IReadOnlyList<OfflinePackStorageReservation> reservations = await inventory.ReadReservationsAsync(cancellationToken);
        IReadOnlyList<OfflinePackStorageReservation> candidates = OfflinePackCleanupPlanner.Plan(states, reservations);
        int removed = 0;
        foreach (OfflinePackStorageReservation candidate in candidates)
        {
            cancellationToken.ThrowIfCancellationRequested();
            await objects.ConfirmAbsentAfterDeleteAsync(candidate, cancellationToken);
            if (!await inventory.ReleaseAbsentAsync(candidate, cancellationToken))
            {
                throw new InvalidOperationException("pack_cleanup_ledger_conflict");
            }
            removed++;
        }
        return removed;
    }
}
