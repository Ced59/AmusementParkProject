using AmusementPark.Application.Features.OfflinePacks.Models;
using AmusementPark.Application.Features.OfflinePacks.Ports;
using AmusementPark.Core.OfflinePacks.Readiness;

namespace AmusementPark.Application.Features.OfflinePacks.Services;

public sealed class DisabledOfflinePackReadService : IOfflinePackReadService
{
    public IReadOnlyList<string> PilotParkIds => Array.Empty<string>();

    public Task<OfflinePackReadSession> OpenAsync(OfflinePackReadRequest request, string? revisionId, string? chunkId,
        CancellationToken cancellationToken) =>
        Task.FromResult(OfflinePackReadSession.Denied(OfflinePackReadDecision.Hidden));
}
