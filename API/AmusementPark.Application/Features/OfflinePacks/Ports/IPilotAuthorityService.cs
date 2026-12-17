using AmusementPark.Application.Features.OfflinePacks.Models;

namespace AmusementPark.Application.Features.OfflinePacks.Ports;

/// <summary>Nonce-only pilot authorities (signed UTC, signed withdrawals).
/// Null means disabled or unprovisioned: fail closed, never a fallback answer.</summary>
public interface IPilotAuthorityService
{
    Task<PilotAuthorityEnvelope?> SignUtcAsync(string nonce, CancellationToken cancellationToken);

    Task<PilotAuthorityEnvelope?> SignWithdrawalsAsync(string nonce, CancellationToken cancellationToken);
}
