namespace AmusementPark.Application.Features.OfflinePacks.Ports;

/// <summary>Exclusive maintenance authorization must remain valid for the entire handle lifetime.
/// A concrete implementation must prevent new readers, drain ALL existing readers and signed
/// URLs, prevent out-of-band writers/deleters, and establish a dedicated unversioned bucket.
/// Never infer these guarantees from feature flags or a timestamp alone. No runtime provider
/// is registered until the serving protocol and operational isolation are qualified.</summary>
public interface IOfflinePackMaintenanceFence
{
    Task<IAsyncDisposable?> TryEnterAsync(CancellationToken cancellationToken);
}
