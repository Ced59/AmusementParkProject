using Microsoft.Extensions.Hosting;
using Microsoft.Extensions.Logging;

namespace AmusementPark.Infrastructure.Services.OfflinePacks;

/// <summary>Deployment candidate instances run with the durable worker disabled so they
/// never compete with the canonical API. Mounted offline pack serving is therefore
/// dormant on those instances; this warning makes a mistakenly disabled canonical
/// worker visible in the startup logs instead of silently stopping downloads.</summary>
public sealed class OfflinePackServingDormantWarningService : IHostedService
{
    private readonly ILogger<OfflinePackServingDormantWarningService> logger;

    public OfflinePackServingDormantWarningService(
        ILogger<OfflinePackServingDormantWarningService> logger)
    {
        this.logger = logger;
    }

    public Task StartAsync(CancellationToken cancellationToken)
    {
        this.logger.LogWarning(
            "Offline pack serving is configured as enabled but the durable background " +
            "job worker is disabled on this instance: serving stays dormant here and " +
            "only the canonical worker instance serves pack downloads.");
        return Task.CompletedTask;
    }

    public Task StopAsync(CancellationToken cancellationToken)
    {
        return Task.CompletedTask;
    }
}
