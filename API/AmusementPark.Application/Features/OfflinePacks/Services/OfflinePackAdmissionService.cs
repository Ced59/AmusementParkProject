using System.Text.Json;
using AmusementPark.Application.Features.BackgroundJobs.Models;
using AmusementPark.Application.Features.BackgroundJobs.Ports;
using AmusementPark.Application.Features.OfflinePacks.Models;
using AmusementPark.Application.Features.OfflinePacks.Ports;

namespace AmusementPark.Application.Features.OfflinePacks.Services;

/// <summary>Internal explicit pilot admission only. Not a public GET, automatic scan or scheduler.
/// Reserve before durable enqueue; an interrupted enqueue can replay the same identity.
/// Share the generation mutex to prevent a stale approval read from reserving an already
/// committed identity after its slot has been released. Reconcile only exact terminal jobs;
/// missing or ambiguous failures retain their reservation.</summary>
public sealed class OfflinePackAdmissionService(
    OfflinePackGenerationPolicy policy,
    IOfflinePackProjectionApprovalReader approvals,
    IOfflinePackAdmissionLedger ledger,
    IDurableBackgroundJobRepository jobs,
    IOfflinePackGenerationLock generationLock)
{
    public async Task<DurableBackgroundJob?> TryEnqueueAsync(OfflinePackBuildRequest request, CancellationToken cancellationToken)
    {
        cancellationToken.ThrowIfCancellationRequested();
        if (!policy.Enabled || !request.IsValid())
        {
            return null;
        }
        await using IAsyncDisposable? mutex = await generationLock.TryAcquireAsync(cancellationToken);
        if (mutex is null)
        {
            return null;
        }
        if (await approvals.ReadAsync(request, cancellationToken) is null)
        {
            return null;
        }
        if (!await ledger.TryReserveAsync(request, cancellationToken))
        {
            if (await ledger.ReconcileTerminalAsync(cancellationToken) == 0
                || !await ledger.TryReserveAsync(request, cancellationToken))
            {
                return null;
            }
        }
        cancellationToken.ThrowIfCancellationRequested();
        DurableBackgroundJob job = await jobs.EnqueueExactAsync(new EnqueueExactBackgroundJobRequest(
            OfflinePackGenerationJobHandler.Kind, request.IdempotencyKey,
            OfflinePackGenerationJobHandler.PayloadVersion, JsonSerializer.SerializeToElement(request)),
            cancellationToken);
        if (job.Status is DurableBackgroundJobStatus.DeadLetter or DurableBackgroundJobStatus.Cancelled
            or DurableBackgroundJobStatus.Succeeded)
        {
            // EnqueueExact can return an existing terminal job. Do not leak a slot
            // on repeated demand. Reconciliation reads durable evidence, not this DTO.
            await ledger.ReconcileTerminalAsync(cancellationToken);
        }
        return job;
    }
}
