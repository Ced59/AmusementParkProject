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
        await using var fence = await maintenance.TryEnterAsync(cancellationToken);
        if (fence is null) return 0;
        await using var mutex = await generationLock.TryAcquireAsync(cancellationToken);
        if (mutex is null) return 0;
        var states = await inventory.ReadPublicationsAsync(cancellationToken);
        var reservations = await inventory.ReadReservationsAsync(cancellationToken);
        var candidates = OfflinePackCleanupPlanner.Plan(states, reservations);
        int removed = 0;
        foreach (var candidate in candidates)
        {
            cancellationToken.ThrowIfCancellationRequested();
            await objects.ConfirmAbsentAfterDeleteAsync(candidate, cancellationToken);
            if (!await inventory.ReleaseAbsentAsync(candidate, cancellationToken))
                throw new InvalidOperationException("pack_cleanup_ledger_conflict");
            removed++;
        }
        return removed;
    }
}
