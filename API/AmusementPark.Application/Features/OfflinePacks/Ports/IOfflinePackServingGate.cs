using AmusementPark.Application.Features.OfflinePacks.Models;

namespace AmusementPark.Application.Features.OfflinePacks.Ports;

/// <summary>Server-controlled, fail-closed read admission. The lease must exclude
/// generation/cleanup and be held until the HTTP response has finished.</summary>
public interface IOfflinePackServingGate
{
    IReadOnlyList<string> PilotParkIds { get; }
    Task<bool> IsVisibleAsync(string parkId, CancellationToken cancellationToken);
    Task<IAsyncDisposable?> TryEnterAsync(CancellationToken cancellationToken);
    Task<OfflinePackServingPermit?> ReadPermitAsync(OfflinePackPublication publication, CancellationToken cancellationToken);
}
