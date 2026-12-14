using AmusementPark.Application.Features.BackgroundJobs.Models;
using AmusementPark.Application.Features.OfflinePacks.Models;
using AmusementPark.Application.Features.OfflinePacks.Ports;

namespace AmusementPark.Application.Features.OfflinePacks.Services;

/// <summary>Internal explicit demand orchestration. Caller must first establish that no
/// verified downloadable current pack is available. The read-only GET paths never call this.
/// Generation remains in the durable worker. No route or default gate registered here.</summary>
public sealed class OfflinePackDemandAdmissionService(
    OfflinePackGenerationPolicy policy,
    IOfflinePackDemandScopeGate gate,
    IOfflinePackDemandApprovalReader approvals,
    OfflinePackAdmissionService admission)
{
    public async Task<DurableBackgroundJob?> TryEnqueueAsync(
        OfflinePackDemandRequest scope, CancellationToken cancellationToken)
    {
        cancellationToken.ThrowIfCancellationRequested();
        if (!policy.Enabled || !scope.IsValid() || !await gate.IsAllowedAsync(scope, cancellationToken))
        {
            return null;
        }
        OfflinePackBuildRequest? request = await approvals.ReadNextApprovedRequestAsync(scope, cancellationToken);
        if (request is null || !request.IsValid() || request.ParkId != scope.ParkId
            || request.Locale != scope.Locale || request.Tier != scope.Tier)
        {
            return null;
        }
        // Recheck the live demand gate after approval resolution. The existing
        // admission service independently revalidates the exact approval and
        // reserves before enqueue. Worker still revalidates before publication.
        if (!await gate.IsAllowedAsync(scope, cancellationToken))
        {
            return null;
        }
        return await admission.TryEnqueueAsync(request, cancellationToken);
    }
}
