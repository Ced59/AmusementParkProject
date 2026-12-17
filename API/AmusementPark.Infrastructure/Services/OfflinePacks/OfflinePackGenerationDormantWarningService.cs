using Microsoft.Extensions.Hosting;
using Microsoft.Extensions.Logging;

namespace AmusementPark.Infrastructure.Services.OfflinePacks;

/// <summary>Deployment candidate instances run with the durable worker disabled so they
/// never compete with the canonical API. Offline pack generation is therefore dormant
/// on those instances; this warning makes a mistakenly disabled canonical worker
/// visible in the startup logs instead of silently stopping generation.</summary>
public sealed class OfflinePackGenerationDormantWarningService : IHostedService
{
    private readonly ILogger<OfflinePackGenerationDormantWarningService> logger;

    public OfflinePackGenerationDormantWarningService(
        ILogger<OfflinePackGenerationDormantWarningService> logger)
    {
        this.logger = logger;
    }

    public Task StartAsync(CancellationToken cancellationToken)
    {
        this.logger.LogWarning(
            "Offline pack generation is configured as enabled but the durable background " +
            "job worker is disabled on this instance: generation stays dormant here and " +
            "only the canonical worker instance generates packs.");
        return Task.CompletedTask;
    }

    public Task StopAsync(CancellationToken cancellationToken)
    {
        return Task.CompletedTask;
    }
}
