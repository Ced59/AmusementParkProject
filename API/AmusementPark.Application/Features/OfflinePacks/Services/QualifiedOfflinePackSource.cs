using System.Security.Cryptography;
using System.Text.Json;
using Apf.Mobile.PackContracts;
using AmusementPark.Application.Features.OfflinePacks.Models;
using AmusementPark.Application.Features.OfflinePacks.Ports;

namespace AmusementPark.Application.Features.OfflinePacks.Services;

/// <summary>Read-only qualification: the exact projection must match an independent approval.
/// Re-read on commit to reject changes, withdrawal or expired rights. This is not a cross-collection
/// transaction; the future serving gate must independently recheck the current authorization.</summary>
public sealed class QualifiedOfflinePackSource(
    IOfflinePackCatalogReader reader,
    IOfflinePackProjectionApprovalReader approvals,
    IOfflinePackMediaReader? mediaReader = null) : IOfflinePackSource
{
    public async Task<OfflinePackBuildInput?> LoadAsync(OfflinePackBuildRequest request, CancellationToken cancellationToken)
    {
        if (!request.IsValid())
        {
            return null;
        }
        OfflinePackProjectionApproval? approval = await approvals.ReadAsync(request, cancellationToken);
        if (approval is null)
        {
            return null;
        }
        PackManifestV1 m = approval.ManifestTemplate;
        if (m.ParkId != request.ParkId || m.RevisionId != request.RevisionId || m.RevisionSequence != request.RevisionSequence
            || m.Locale != request.Locale || m.Tier != request.Tier
            || !m.Rights.Any(r => r.Id == approval.RightId && r.Offline && r.Transformation))
        {
            return null;
        }
        OfflinePackCatalogProjection? projection = await reader.ReadAsync(request.ParkId, request.Locale, cancellationToken);
        if (projection is null)
        {
            return null;
        }
        IReadOnlyList<OfflinePackMediaAsset> media = Array.Empty<OfflinePackMediaAsset>();
        if (request.Tier == "complete")
        {
            if (mediaReader is null)
            {
                return null;
            }
            media = await mediaReader.ReadAsync(projection, request.Locale, cancellationToken);
            if (media.Count == 0)
            {
                return null;
            }
        }
        if (OfflinePackProjectionCodec.Fingerprint(projection, media) != approval.ProjectionSha256)
        {
            return null;
        }
        return new OfflinePackBuildInput(projection.Park, request.Locale, true, approval.RightId,
            m, approval.ValidationContext)
        { Projection = projection, ApprovalStamp = ComputeApprovalStamp(approval), ProjectionSha256 = approval.ProjectionSha256, Media = media };
    }

    public async Task<PackValidationContext?> RevalidateAsync(OfflinePackBuildRequest request, string? expectedApprovalStamp, PackManifestV1 expectedManifest, CancellationToken cancellationToken)
    {
        if (expectedApprovalStamp is null)
        {
            return null;
        }
        OfflinePackBuildInput? current = await LoadAsync(request, cancellationToken);
        if (current is null || current.ApprovalStamp != expectedApprovalStamp)
        {
            return null;
        }
        // The signed manifest was already schema-validated. Recheck semantics and freshness
        // against the independently refreshed context without recompressing or uploading again.
        PackManifestValidator.ValidateNewRevision(expectedManifest, current.ValidationContext);
        return current.ValidationContext;
    }

    public static string ComputeApprovalStamp(OfflinePackProjectionApproval approval) =>
        Convert.ToHexString(SHA256.HashData(JsonSerializer.SerializeToUtf8Bytes(new
        {
            approval.ProjectionSha256, approval.RightId, approval.ManifestTemplate
        }))).ToLowerInvariant();
}
