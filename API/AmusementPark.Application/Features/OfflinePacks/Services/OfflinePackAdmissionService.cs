using System.Text.Json;
using AmusementPark.Application.Features.BackgroundJobs.Models;
using AmusementPark.Application.Features.BackgroundJobs.Ports;
using AmusementPark.Application.Features.OfflinePacks.Models;
using AmusementPark.Application.Features.OfflinePacks.Ports;

namespace AmusementPark.Application.Features.OfflinePacks.Services;

/// <summary>Internal explicit pilot admission only. Not a public GET, automatic scan or scheduler.
/// Reserve before durable enqueue; an interrupted enqueue can replay the same identity.
/// Never release a reservation automatically on failure.</summary>
public sealed class OfflinePackAdmissionService(
    OfflinePackGenerationPolicy policy,
    IOfflinePackProjectionApprovalReader approvals,
    IOfflinePackAdmissionLedger ledger,
    IDurableBackgroundJobRepository jobs)
{
    public async Task<DurableBackgroundJob?> TryEnqueueAsync(OfflinePackBuildRequest request, CancellationToken cancellationToken)
    {
        cancellationToken.ThrowIfCancellationRequested();
        if (!policy.Enabled || !request.IsValid())
        {
            return null;
        }
        if (await approvals.ReadAsync(request, cancellationToken) is null)
        {
            return null;
        }
        if (!await ledger.TryReserveAsync(request, cancellationToken))
        {
            return null;
        }
        cancellationToken.ThrowIfCancellationRequested();
        return await jobs.EnqueueExactAsync(new EnqueueExactBackgroundJobRequest(
            OfflinePackGenerationJobHandler.Kind, request.IdempotencyKey,
            OfflinePackGenerationJobHandler.PayloadVersion, JsonSerializer.SerializeToElement(request)),
            cancellationToken);
    }
}
