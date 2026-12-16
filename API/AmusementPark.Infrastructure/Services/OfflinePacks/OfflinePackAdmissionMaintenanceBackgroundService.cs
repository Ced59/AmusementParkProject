using AmusementPark.Application.Features.OfflinePacks.Services;
using Microsoft.Extensions.DependencyInjection;
using Microsoft.Extensions.Hosting;
using Microsoft.Extensions.Logging;

namespace AmusementPark.Infrastructure.Services.OfflinePacks;

/// <summary>Optional low-frequency reservation maintenance in the existing API process.
/// Optional, independently authorized orphan cleanup. Never detaches a publication.
/// The next interval starts after the previous pass completes; no overlapping ticks.</summary>
public sealed class OfflinePackAdmissionMaintenanceBackgroundService : BackgroundService
{
    internal static readonly TimeSpan Interval = TimeSpan.FromMinutes(5);
    private readonly IServiceScopeFactory scopes;
    private readonly ILogger<OfflinePackAdmissionMaintenanceBackgroundService> logger;
    private readonly Func<TimeSpan, CancellationToken, Task> delay;

    public OfflinePackAdmissionMaintenanceBackgroundService(IServiceScopeFactory scopes,
        ILogger<OfflinePackAdmissionMaintenanceBackgroundService> logger)
        : this(scopes, logger, Task.Delay)
    {
    }

    internal OfflinePackAdmissionMaintenanceBackgroundService(IServiceScopeFactory scopes,
        ILogger<OfflinePackAdmissionMaintenanceBackgroundService> logger,
        Func<TimeSpan, CancellationToken, Task> delay)
    {
        this.scopes = scopes;
        this.logger = logger;
        this.delay = delay;
    }

    protected override async Task ExecuteAsync(CancellationToken stoppingToken)
    {
        try
        {
            while (!stoppingToken.IsCancellationRequested)
            {
                await delay(Interval, stoppingToken);
                await RunOnceAsync(stoppingToken);
            }
        }
        catch (OperationCanceledException) when (stoppingToken.IsCancellationRequested)
        {
            // Normal host shutdown; never recover by stealing a lock.
        }
    }

    internal async Task RunOnceAsync(CancellationToken cancellationToken)
    {
        cancellationToken.ThrowIfCancellationRequested();
        try
        {
            await using AsyncServiceScope scope = scopes.CreateAsyncScope();
            OfflinePackAdmissionService admission = scope.ServiceProvider.GetRequiredService<OfflinePackAdmissionService>();
            (int released, int recovered) = await admission.RunMaintenanceAsync(cancellationToken);
            cancellationToken.ThrowIfCancellationRequested();
            OfflinePackCleanupService? cleanup = scope.ServiceProvider.GetService<OfflinePackCleanupService>();
            if (cleanup is not null)
            {
                using CancellationTokenSource deadline = CancellationTokenSource.CreateLinkedTokenSource(cancellationToken);
                deadline.CancelAfter(TimeSpan.FromSeconds(30));
                int? removed = await cleanup.TryRunBatchAsync(deadline.Token);
                if (removed is null)
                {
                    return;
                }
                if (removed > 0)
                {
                    logger.LogInformation("Offline pack maintenance released {Count} orphan reservations.", removed);
                }
            }
            cancellationToken.ThrowIfCancellationRequested();
            OfflinePackPrebuildService? prebuild = scope.ServiceProvider.GetService<OfflinePackPrebuildService>();
            if (prebuild is not null)
            {
                await prebuild.TryScheduleAsync(cancellationToken);
            }
            if (released > 0 || recovered > 0)
            {
                logger.LogInformation("Offline pack admission maintenance: {Released} slots released, {Recovered} requests recovered.",
                    released, recovered);
            }
        }
        catch (OperationCanceledException) when (cancellationToken.IsCancellationRequested)
        {
            throw;
        }
        catch (Exception exception)
        {
            // Do not log raw job payloads, approval documents, URIs or credentials.
            logger.LogWarning("Offline pack admission maintenance failed ({FailureType}).", exception.GetType().Name);
        }
    }
}
