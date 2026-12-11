using AmusementPark.Application.Features.OfflinePacks.Models;

namespace AmusementPark.Application.Features.OfflinePacks.Ports;

/// <summary>Resolve the exact independently approved advancing revision for a requested scope.
/// This is not permission to serve a pack or to approve a new projection.</summary>
public interface IOfflinePackDemandApprovalReader
{
    Task<OfflinePackBuildRequest?> ReadNextApprovedRequestAsync(
        OfflinePackDemandRequest scope, CancellationToken cancellationToken);
}
