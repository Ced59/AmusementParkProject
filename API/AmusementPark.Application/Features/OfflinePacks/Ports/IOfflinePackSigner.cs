using Apf.Mobile.PackContracts;

namespace AmusementPark.Application.Features.OfflinePacks.Ports;

/// <summary>Protected signer; signs the exact payload bytes with ES256-P1363.
/// No key material in job payload, repository or logs.</summary>
public interface IOfflinePackSigner
{
    Task<PackEnvelopeV1> SignAsync(ReadOnlyMemory<byte> payload, CancellationToken cancellationToken);
}
