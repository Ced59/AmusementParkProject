using AmusementPark.Application.Features.OfflinePacks.Models;
using AmusementPark.Application.Features.OfflinePacks.Ports;

namespace AmusementPark.Application.Features.OfflinePacks.Services;

/// <summary>Read-only qualification: the exact projection must match an independent approval.
/// Re-read on commit to reject changes, withdrawal or expired rights. This is not a cross-collection
/// transaction; the future serving gate must independently recheck the current authorization.</summary>
public sealed class QualifiedOfflinePackSource(
    IOfflinePackCatalogReader reader,
    IOfflinePackProjectionApprovalReader approvals) : IOfflinePackSource
{
    public async Task<OfflinePackBuildInput?> LoadAsync(OfflinePackBuildRequest request, CancellationToken cancellationToken)
    {
        if (!request.IsValid()) return null;
        var approval = await approvals.ReadAsync(request, cancellationToken);
        if (approval is null) return null;
        var m = approval.ManifestTemplate;
        if (m.ParkId != request.ParkId || m.RevisionId != request.RevisionId || m.RevisionSequence != request.RevisionSequence
            || m.Locale != request.Locale || m.Tier != request.Tier
            || !m.Rights.Any(r => r.Id == approval.RightId && r.Offline && r.Transformation))
            return null;
        var projection = await reader.ReadAsync(request.ParkId, request.Locale, cancellationToken);
        if (projection is null || OfflinePackProjectionCodec.Fingerprint(projection) != approval.ProjectionSha256)
            return null;
        return new OfflinePackBuildInput(projection.Park, request.Locale, true, approval.RightId,
            m, approval.ValidationContext) { Projection = projection };
    }

    public async Task<bool> IsCurrentAsync(OfflinePackBuildRequest request, CancellationToken cancellationToken) =>
        await LoadAsync(request, cancellationToken) is not null;
}
