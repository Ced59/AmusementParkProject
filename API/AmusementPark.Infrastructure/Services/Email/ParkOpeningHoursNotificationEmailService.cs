using System.Globalization;
using System.Text;
using AmusementPark.Application.Features.ParkOpeningHours.Ports;
using AmusementPark.Application.Ports;
using AmusementPark.Infrastructure.Configuration.Email;
using Microsoft.Extensions.Logging;

namespace AmusementPark.Infrastructure.Services.Email;

public sealed class ParkOpeningHoursNotificationEmailService : IParkOpeningHoursNotificationService
{
    private readonly IEmailSender emailSender;
    private readonly EmailNotificationSettings settings;
    private readonly BrandedEmailTemplateRenderer templateRenderer;
    private readonly ILogger<ParkOpeningHoursNotificationEmailService> logger;

    public ParkOpeningHoursNotificationEmailService(
        IEmailSender emailSender,
        EmailNotificationSettings settings,
        BrandedEmailTemplateRenderer templateRenderer,
        ILogger<ParkOpeningHoursNotificationEmailService> logger)
    {
        this.emailSender = emailSender;
        this.settings = settings;
        this.templateRenderer = templateRenderer;
        this.logger = logger;
    }

    public async Task NotifyCoverageThresholdReachedAsync(ParkOpeningHoursCoverageNotification notification, CancellationToken cancellationToken)
    {
        ArgumentNullException.ThrowIfNull(notification);

        if (!this.settings.OpeningHoursCoverageNotificationsEnabled || string.IsNullOrWhiteSpace(this.settings.AdminAddress))
        {
            return;
        }

        try
        {
            string title = notification.ThresholdDays == 0
                ? "Horaires expires"
                : "Horaires a completer";
            string paragraph = notification.ThresholdDays == 0
                ? "Les horaires renseignes pour ce parc ne couvrent plus la date locale courante."
                : "Les horaires renseignes pour ce parc arrivent au seuil de couverture configure.";

            string htmlBody = this.templateRenderer.Render(new BrandedEmailTemplateModel
            {
                Preheader = $"Alerte horaires pour {notification.ParkName}.",
                Badge = "Horaires",
                Title = title,
                Paragraphs = new[]
                {
                    paragraph,
                    "Cette notification concerne uniquement un parc avec des horaires deja renseignes.",
                },
                Metrics = new[]
                {
                    new BrandedEmailMetric("Parc", notification.ParkName),
                    new BrandedEmailMetric("Park ID", notification.ParkId),
                    new BrandedEmailMetric("Jours complets", notification.CompleteForDays.ToString(CultureInfo.InvariantCulture)),
                    new BrandedEmailMetric("Seuil", notification.ThresholdDays.ToString(CultureInfo.InvariantCulture)),
                    new BrandedEmailMetric("Couvert jusqu'au", FormatDate(notification.CompleteUntilDate)),
                    new BrandedEmailMetric("Date locale", FormatDate(notification.LocalDate)),
                    new BrandedEmailMetric("Fuseau", notification.TimeZoneId),
                },
                FooterNote = "Notification interne de maintenance des horaires de parcs.",
            });

            await this.emailSender.SendAsync(
                this.settings.AdminAddress,
                ResolveSubject(notification),
                htmlBody,
                cancellationToken);
        }
        catch (OperationCanceledException) when (cancellationToken.IsCancellationRequested)
        {
            throw;
        }
        catch (Exception exception)
        {
            this.logger.LogError(exception, "Opening hours coverage notification email could not be sent for park {ParkId} and threshold {ThresholdDays}.", notification.ParkId, notification.ThresholdDays);
        }
    }

    public async Task NotifyExpiredDigestAsync(ParkOpeningHoursExpiredDigest digest, CancellationToken cancellationToken)
    {
        ArgumentNullException.ThrowIfNull(digest);

        if (!this.settings.OpeningHoursExpiredDigestEnabled || string.IsNullOrWhiteSpace(this.settings.AdminAddress))
        {
            return;
        }

        if (digest.Parks.Count == 0)
        {
            return;
        }

        try
        {
            List<BrandedEmailMetric> metrics = new List<BrandedEmailMetric>
            {
                new BrandedEmailMetric("Parcs concernés", digest.Parks.Count.ToString(CultureInfo.InvariantCulture)),
                new BrandedEmailMetric("Date du récapitulatif", FormatDate(DateOnly.FromDateTime(digest.SentAtUtc))),
            };
            foreach (ParkOpeningHoursExpiredDigestEntry park in digest.Parks)
            {
                metrics.Add(new BrandedEmailMetric(FormatParkLabel(park), FormatParkDetails(park)));
            }

            string htmlBody = this.templateRenderer.Render(new BrandedEmailTemplateModel
            {
                Preheader = $"{digest.Parks.Count} parcs visibles en activité ont des horaires expirés.",
                Badge = "Horaires",
                Title = "Horaires expirés : récapitulatif hebdomadaire",
                Paragraphs = new[]
                {
                    "Ces parcs sont visibles sur le site, toujours en activité, et leurs horaires renseignés ne couvrent plus la date du jour.",
                    "La liste est recalculée au moment de l'envoi : un parc dont le statut ou la visibilité a changé, ou dont les horaires ont été prolongés, n'y figure plus.",
                },
                Metrics = metrics,
                FooterNote = "Notification interne hebdomadaire de maintenance des horaires de parcs.",
            });

            await this.emailSender.SendAsync(
                new EmailMessage(
                    this.settings.AdminAddress,
                    "Récapitulatif hebdomadaire des horaires expirés - Amusement Park",
                    htmlBody,
                    BuildDigestTextBody(digest)),
                cancellationToken);
        }
        catch (OperationCanceledException) when (cancellationToken.IsCancellationRequested)
        {
            throw;
        }
        catch (Exception exception)
        {
            this.logger.LogError(exception, "Opening hours expired digest email could not be sent.");
        }
    }

    private static string BuildDigestTextBody(ParkOpeningHoursExpiredDigest digest)
    {
        StringBuilder builder = new StringBuilder();
        builder.AppendLine("Horaires expirés : récapitulatif hebdomadaire");
        builder.AppendLine();
        builder.AppendLine($"{digest.Parks.Count} parcs visibles en activité ont des horaires expirés au {FormatDate(DateOnly.FromDateTime(digest.SentAtUtc))} :");
        builder.AppendLine();
        foreach (ParkOpeningHoursExpiredDigestEntry park in digest.Parks)
        {
            builder.AppendLine($"- {FormatParkLabel(park)} : {FormatParkDetails(park)}");
        }

        builder.AppendLine();
        builder.AppendLine("La liste est recalculée au moment de l'envoi.");
        return builder.ToString();
    }

    private static string FormatParkLabel(ParkOpeningHoursExpiredDigestEntry park)
    {
        return string.IsNullOrWhiteSpace(park.CountryCode)
            ? park.ParkName
            : $"{park.ParkName} ({park.CountryCode})";
    }

    private static string FormatParkDetails(ParkOpeningHoursExpiredDigestEntry park)
    {
        string lastVerified = park.LastVerifiedAtUtc.HasValue
            ? FormatDate(DateOnly.FromDateTime(park.LastVerifiedAtUtc.Value))
            : "non disponible";
        return $"Couvert jusqu'au {FormatDate(park.CoverageEndDate)} · {park.DaysSinceCoverageEnded} j sans couverture · Dernier jour renseigné {FormatDate(park.LastDate)} · Vérifié le {lastVerified}";
    }

    private static string ResolveSubject(ParkOpeningHoursCoverageNotification notification)
    {
        return notification.ThresholdDays == 0
            ? "Horaires expires - Amusement Park"
            : "Horaires a completer - Amusement Park";
    }

    private static string FormatDate(DateOnly? value)
    {
        return value.HasValue
            ? FormatDate(value.Value)
            : "non disponible";
    }

    private static string FormatDate(DateOnly value)
    {
        return value.ToString("yyyy-MM-dd", CultureInfo.InvariantCulture);
    }
}
