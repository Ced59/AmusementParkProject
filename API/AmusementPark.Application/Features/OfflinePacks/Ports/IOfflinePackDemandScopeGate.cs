using AmusementPark.Application.Features.OfflinePacks.Models;

namespace AmusementPark.Application.Features.OfflinePacks.Ports;

/// <summary>Server-owned eligibility and demand admission policy. A concrete provider must
/// enforce live visibility, rights, operational scope and request abuse controls, not trust
/// client assertions. No default provider or public endpoint is registered in this tranche.</summary>
public interface IOfflinePackDemandScopeGate
{
    Task<bool> IsAllowedAsync(OfflinePackDemandRequest scope, CancellationToken cancellationToken);
}
