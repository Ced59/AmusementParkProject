using AmusementPark.Application.Features.OfflinePacks.Models;

namespace AmusementPark.Application.Features.OfflinePacks.Ports;

/// <summary>Atomic publication boundary. Implementation must preserve committed revision identities,
/// enforce monotonic sequence and idempotency, and reject conflicting same-revision content.
/// No public read path in IMP-015. A true result means committed or identical logical revision.
/// A false result means conflict; no publication side effects.</summary>
public interface IOfflinePackPublicationStore
{
    Task<bool> IsCommittedAsync(OfflinePackBuildRequest request, CancellationToken cancellationToken);
    Task<bool> TryCommitAsync(OfflinePackPublication publication, CancellationToken cancellationToken);
}
