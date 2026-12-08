namespace AmusementPark.Application.Features.OfflinePacks.Ports;

/// <summary>Atomically reserve logical bytes for a unique SHA-256 object before PUT.
/// Reservations survive failed writes and crashes; exact retries do not consume additional
/// budget. No automatic reclamation until safe deletion is independently established.</summary>
public interface IOfflinePackStorageBudget
{
    Task<bool> TryReserveAsync(string sha256, long bytes, CancellationToken cancellationToken);
}
