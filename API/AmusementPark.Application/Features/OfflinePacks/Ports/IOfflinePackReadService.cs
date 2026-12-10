using AmusementPark.Application.Features.OfflinePacks.Models;

namespace AmusementPark.Application.Features.OfflinePacks.Ports;

public interface IOfflinePackReadService
{
    IReadOnlyList<string> PilotParkIds { get; }

    /// <summary>No revision: readiness; exact revision without chunk: envelope;
    /// exact revision and signed chunk ID: immutable representation. No generation.</summary>
    Task<OfflinePackReadSession> OpenAsync(OfflinePackReadRequest request, string? revisionId, string? chunkId,
        CancellationToken cancellationToken);
}
