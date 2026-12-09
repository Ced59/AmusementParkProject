using AmusementPark.Application.Features.OfflinePacks.Models;

namespace AmusementPark.Application.Features.OfflinePacks.Ports;

/// <summary>Read the current, independently verified approval for one revision.
/// No inferred rights, no automatic approval and no writes to the source catalogue.</summary>
public interface IOfflinePackProjectionApprovalReader
{
    Task<OfflinePackProjectionApproval?> ReadAsync(OfflinePackBuildRequest request, CancellationToken cancellationToken);
}
