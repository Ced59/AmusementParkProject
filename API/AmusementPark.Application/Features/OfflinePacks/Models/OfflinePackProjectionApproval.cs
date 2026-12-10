using Apf.Mobile.PackContracts;

namespace AmusementPark.Application.Features.OfflinePacks.Models;

/// <summary>Independent explicit authorization of the exact projected bytes for this revision and locale.
/// An approval provider must verify the provenance and rights of ALL records and coordinates;
/// source visibility alone is not a license. No self-issued approval from a job payload.</summary>
public sealed record OfflinePackProjectionApproval(
    string ProjectionSha256,
    string RightId,
    PackManifestV1 ManifestTemplate,
    PackValidationContext ValidationContext);
