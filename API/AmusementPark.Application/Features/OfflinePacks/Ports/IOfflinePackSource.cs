using AmusementPark.Application.Features.OfflinePacks.Models;
using Apf.Mobile.PackContracts;

namespace AmusementPark.Application.Features.OfflinePacks.Ports;

/// <summary>Provides independently qualified, bounded, coherent source snapshots.
/// Never trust rights, revision or visibility from a public request. A withdrawn or
/// missing source returns null. Currentness must be rechecked before committing.
/// </summary>
public interface IOfflinePackSource
{
    Task<OfflinePackBuildInput?> LoadAsync(OfflinePackBuildRequest request, CancellationToken cancellationToken);
    Task<PackValidationContext?> RevalidateAsync(OfflinePackBuildRequest request, string? expectedApprovalStamp, PackManifestV1 expectedManifest, CancellationToken cancellationToken);
}
