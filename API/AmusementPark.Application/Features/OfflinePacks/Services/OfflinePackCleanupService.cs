using AmusementPark.Application.Features.OfflinePacks.Models;
using AmusementPark.Application.Features.OfflinePacks.Ports;

namespace AmusementPark.Application.Features.OfflinePacks.Services;

/// <summary>Bounded maintenance only, never on a request path.
/// Requires independently established reader exclusion and the same global writer mutex.</summary>
public sealed class OfflinePackCleanupService(
    IOfflinePackMaintenanceFence maintenance,
    IOfflinePackGenerationLock generationLock,
    IOfflinePackCleanupInventory inventory,
    IOfflinePackCleanupObjectStore objects)
{
    public async Task<int> RunBatchAsync(CancellationToken cancellationToken) =>
        await TryRunBatchAsync(cancellationToken) ?? 0;

    /// <summary>Null means maintenance could not establish both fences. Never prebuild on that pass.</summary>
    public async Task<int?> TryRunBatchAsync(CancellationToken cancellationToken)
    {
        cancellationToken.ThrowIfCancellationRequested();
        await using IAsyncDisposable? fence = await maintenance.TryEnterAsync(cancellationToken);
        if (fence is null)
        {
            return null;
        }
        IAsyncDisposable? mutex = await generationLock.TryAcquireAsync(cancellationToken);
        if (mutex is null)
        {
            return null;
        }
        bool release = true;
        try
        {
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
        catch (OfflinePackUncertainMutationException)
        {
            // Do not admit a reader or a new generation during an unresolved remote mutation.
            // Operator recovery must first establish quiescence. No lock stealing.
            release = false;
            throw;
        }
        finally
        {
            if (release)
            {
                await mutex.DisposeAsync();
            }
        }
    }
}
