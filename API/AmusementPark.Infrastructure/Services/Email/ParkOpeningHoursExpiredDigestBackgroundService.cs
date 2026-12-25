using AmusementPark.Application.Features.ParkOpeningHours.Services;
using AmusementPark.Infrastructure.Configuration.Email;
using Microsoft.Extensions.DependencyInjection;
using Microsoft.Extensions.Hosting;
using Microsoft.Extensions.Logging;

namespace AmusementPark.Infrastructure.Services.Email;

public sealed class ParkOpeningHoursExpiredDigestBackgroundService : BackgroundService
{
    private readonly IServiceScopeFactory serviceScopeFactory;
    private readonly EmailNotificationSettings settings;
    private readonly ILogger<ParkOpeningHoursExpiredDigestBackgroundService> logger;

    public ParkOpeningHoursExpiredDigestBackgroundService(
        IServiceScopeFactory serviceScopeFactory,
        EmailNotificationSettings settings,
        ILogger<ParkOpeningHoursExpiredDigestBackgroundService> logger)
    {
        this.serviceScopeFactory = serviceScopeFactory;
        this.settings = settings;
        this.logger = logger;
    }

    protected override async Task ExecuteAsync(CancellationToken stoppingToken)
    {
        if (!this.IsEnabled())
        {
            return;
        }

        await this.ProcessAsync(stoppingToken);

        while (!stoppingToken.IsCancellationRequested)
        {
            TimeSpan delay = this.ResolveDelayUntilNextRun(DateTime.UtcNow);
            await Task.Delay(delay, stoppingToken);

            if (!this.IsEnabled())
            {
                continue;
            }

            await this.ProcessAsync(stoppingToken);
        }
    }

    private bool IsEnabled()
    {
        return this.settings.OpeningHoursExpiredDigestEnabled
            && !string.IsNullOrWhiteSpace(this.settings.AdminAddress);
    }

    private async Task ProcessAsync(CancellationToken cancellationToken)
    {
        try
        {
            using IServiceScope scope = this.serviceScopeFactory.CreateScope();
            ParkOpeningHoursExpiredDigestProcessor processor = scope.ServiceProvider.GetRequiredService<ParkOpeningHoursExpiredDigestProcessor>();
            bool sent = await processor.ProcessAsync(cancellationToken);
            if (sent)
            {
                this.logger.LogInformation("Opening hours expired parks weekly digest sent.");
            }
        }
        catch (OperationCanceledException) when (cancellationToken.IsCancellationRequested)
        {
            throw;
        }
        catch (Exception exception)
        {
            this.logger.LogError(exception, "Opening hours expired parks weekly digest processing failed.");
        }
    }

    private TimeSpan ResolveDelayUntilNextRun(DateTime utcNow)
    {
        TimeZoneInfo timeZone = this.ResolveTimeZone();
        DateTime utcInstant = DateTime.SpecifyKind(utcNow, DateTimeKind.Utc);
        DateTime localNow = TimeZoneInfo.ConvertTimeFromUtc(utcInstant, timeZone);

        DayOfWeek targetDay = Enum.IsDefined(this.settings.OpeningHoursExpiredDigestDayOfWeek)
            ? this.settings.OpeningHoursExpiredDigestDayOfWeek
            : DayOfWeek.Monday;
        int daysAhead = ((int)targetDay - (int)localNow.DayOfWeek + 7) % 7;
        DateTime localScheduled = localNow.Date
            .AddDays(daysAhead)
            .AddHours(Math.Clamp(this.settings.OpeningHoursExpiredDigestHour, 0, 23))
            .AddMinutes(Math.Clamp(this.settings.OpeningHoursExpiredDigestMinute, 0, 59));
        if (localScheduled <= localNow)
        {
            localScheduled = localScheduled.AddDays(7);
        }

        DateTime utcScheduled = TimeZoneInfo.ConvertTimeToUtc(localScheduled, timeZone);
        TimeSpan delay = utcScheduled - utcInstant;
        return delay < TimeSpan.Zero ? TimeSpan.Zero : delay;
    }

    private TimeZoneInfo ResolveTimeZone()
    {
        string configuredTimeZoneId = this.settings.OpeningHoursExpiredDigestTimeZoneId;
        if (!string.IsNullOrWhiteSpace(configuredTimeZoneId) && TimeZoneInfo.TryFindSystemTimeZoneById(configuredTimeZoneId.Trim(), out TimeZoneInfo? directTimeZone))
        {
            return directTimeZone;
        }

        if (!string.IsNullOrWhiteSpace(configuredTimeZoneId)
            && TimeZoneInfo.TryConvertIanaIdToWindowsId(configuredTimeZoneId.Trim(), out string? windowsTimeZoneId)
            && !string.IsNullOrWhiteSpace(windowsTimeZoneId)
            && TimeZoneInfo.TryFindSystemTimeZoneById(windowsTimeZoneId, out TimeZoneInfo? windowsTimeZone))
        {
            return windowsTimeZone;
        }

        if (!string.IsNullOrWhiteSpace(configuredTimeZoneId)
            && TimeZoneInfo.TryConvertWindowsIdToIanaId(configuredTimeZoneId.Trim(), out string? ianaTimeZoneId)
            && !string.IsNullOrWhiteSpace(ianaTimeZoneId)
            && TimeZoneInfo.TryFindSystemTimeZoneById(ianaTimeZoneId, out TimeZoneInfo? ianaTimeZone))
        {
            return ianaTimeZone;
        }

        return TimeZoneInfo.Utc;
    }
}
