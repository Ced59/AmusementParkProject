using Apf.Mobile.PackContracts;

namespace AmusementPark.Application.Features.OfflinePacks.Ports;

/// <summary>Independent authenticated trust; never take the key from the signer response.</summary>
public interface IOfflinePackTrustProvider
{
    Task<PackTrustSnapshot> GetAsync(CancellationToken cancellationToken);
}
