using AmusementPark.Application.Features.OfflinePacks.Models;
using AmusementPark.Application.Features.OfflinePacks.Ports;

namespace AmusementPark.Application.Features.OfflinePacks.Services;

/// <summary>Server-initiated prebuild of one approved FR Essential revision per pass.
/// No HTTP caller, scan, key access or storage mutation in the scheduler. Only
/// the durable generation worker builds artifacts and publishes a pointer.</summary>
public sealed class OfflinePackPrebuildService(
    OfflinePackGenerationPolicy policy,
    OfflinePackDemandRequest scope,
    IOfflinePackDemandApprovalReader approvals,
    IOfflinePackSource source,
    OfflinePackAdmissionService admission)
{
    public async Task<bool> TryScheduleAsync(CancellationToken cancellationToken)
    {
        cancellationToken.ThrowIfCancellationRequested();
        if (!policy.Enabled || !scope.IsValid() || scope.Locale != "fr" || scope.Tier != "essential")
        {
            return false;
        }

        // The Mongo reader rejects current, retired, detached/replayed and
        // unapproved identities before any catalogue projection is requested.
        OfflinePackBuildRequest? request = await approvals.ReadNextApprovedRequestAsync(scope, cancellationToken);
        if (request is null || !request.IsValid() || request.ParkId != scope.ParkId
            || request.Locale != scope.Locale || request.Tier != scope.Tier)
        {
            return false;
        }

        // Avoid consuming a durable job identity on a missing or mismatched
        // projection. Admission checks the approval again under its mutex and
        // the worker independently requalifies the live bytes before publishing.
        cancellationToken.ThrowIfCancellationRequested();
        OfflinePackBuildInput? snapshot = await source.LoadAsync(request, cancellationToken);
        if (snapshot is null || !snapshot.OfflineRightConfirmed || snapshot.ResolvedLocale != request.Locale
            || snapshot.Park.Id != request.ParkId
            || !OfflinePackPublicationTransition.IsApprovalBinding(snapshot.ProjectionSha256, snapshot.ApprovalStamp)
            || snapshot.ManifestTemplate.ParkId != request.ParkId
            || snapshot.ManifestTemplate.RevisionId != request.RevisionId
            || snapshot.ManifestTemplate.RevisionSequence != request.RevisionSequence
            || snapshot.ManifestTemplate.Locale != request.Locale || snapshot.ManifestTemplate.Tier != request.Tier)
        {
            return false;
        }
        return await admission.TryEnqueueAsync(request, cancellationToken) is not null;
    }
}
