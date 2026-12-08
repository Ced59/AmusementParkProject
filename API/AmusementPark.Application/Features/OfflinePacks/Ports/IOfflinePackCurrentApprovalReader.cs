using AmusementPark.Application.Features.OfflinePacks.Models;

namespace AmusementPark.Application.Features.OfflinePacks.Ports;

/// <summary>Read independent approval for the exact current committed publication.
/// Not a public serving authorization: caller still needs visibility, trust, objects,
/// invalidation, compatibility and reader fence. Never pass a client-supplied pointer.</summary>
public interface IOfflinePackCurrentApprovalReader
{
    Task<OfflinePackProjectionApproval?> ReadForCurrentAsync(
        OfflinePackPublication expected, CancellationToken cancellationToken);
}
