using AmusementPark.Application.Features.OfflinePacks.Models;

namespace AmusementPark.Application.Features.OfflinePacks.Ports;

/// <summary>Independent cache policy, queried under both maintenance fences.
/// Return only exact permitted revision identities; no inferred permission from
/// storage pressure or age. No runtime implementation is authorized yet.</summary>
public interface IOfflinePackEvictionPermissionReader
{
    Task<IReadOnlySet<OfflinePackBuildRequest>> ReadPermittedAsync(CancellationToken cancellationToken);
}
