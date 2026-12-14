using AmusementPark.Application.Features.OfflinePacks.Models;

namespace AmusementPark.Application.Features.OfflinePacks.Ports;

/// <summary>Independent cache policy, queried under both maintenance fences.
/// Return only exact permitted revision identities; no inferred permission from
/// storage pressure or age. Every approval writer must participate in the same
/// non-expiring generation mutex held by the eviction service. No runtime wiring yet.</summary>
public interface IOfflinePackEvictionPermissionReader
{
    Task<IReadOnlySet<OfflinePackBuildRequest>> ReadPermittedAsync(CancellationToken cancellationToken);
}
