using AmusementPark.Core.Domain.Parks;
using Apf.Mobile.PackContracts;

namespace AmusementPark.Application.Features.OfflinePacks.Models;

/// <summary>Internal qualified source snapshot. Never deserialize from a public download request.
/// A real snapshot provider must establish coherent revision, locale and rights independently.</summary>
public sealed record OfflinePackBuildInput(
    Park Park,
    string? ResolvedLocale,
    bool OfflineRightConfirmed,
    string CatalogRightId,
    PackManifestV1 ManifestTemplate,
    PackValidationContext ValidationContext)
{
    public string? ApprovalStamp { get; init; }
    public string? ProjectionSha256 { get; init; }
    public IReadOnlyList<OfflinePackMediaAsset> Media { get; init; } = Array.Empty<OfflinePackMediaAsset>();
    public OfflinePackCatalogProjection? Projection { get; init; }
}
