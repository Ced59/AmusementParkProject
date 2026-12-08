namespace AmusementPark.Application.Features.OfflinePacks.Ports;

/// <summary>Exclusive across workers and processes. No automatic expiry: a crashed owner
/// requires explicit, audited recovery after verifying that all previous writers have stopped.
/// The lock must remain held until the handler has actually finished, including cancellation.</summary>
public interface IOfflinePackGenerationLock
{
    Task<IAsyncDisposable?> TryAcquireAsync(CancellationToken cancellationToken);
}
