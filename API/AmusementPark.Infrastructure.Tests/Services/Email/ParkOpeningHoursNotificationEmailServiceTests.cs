using AmusementPark.Application.Features.ParkOpeningHours.Ports;
using AmusementPark.Application.Ports;
using AmusementPark.Infrastructure.Configuration.Email;
using AmusementPark.Infrastructure.Services.Email;
using Microsoft.Extensions.Logging;
using Moq;
using Xunit;

namespace AmusementPark.Infrastructure.Tests.Services.Email;

public sealed class ParkOpeningHoursNotificationEmailServiceTests
{
    [Fact]
    public async Task NotifyExpiredDigestAsync_ShouldSendNamedListWithTextAlternativeToAdmin()
    {
        EmailMessage? message = null;
        Mock<IEmailSender> emailSender = new Mock<IEmailSender>(MockBehavior.Strict);
        emailSender
            .Setup(sender => sender.SendAsync(It.IsAny<EmailMessage>(), It.IsAny<CancellationToken>()))
            .Callback<EmailMessage, CancellationToken>((captured, _) => message = captured)
            .Returns(Task.CompletedTask);
        ParkOpeningHoursNotificationEmailService service = CreateService(emailSender.Object, digestEnabled: true);

        ParkOpeningHoursExpiredDigest digest = new ParkOpeningHoursExpiredDigest
        {
            SentAtUtc = new DateTime(2026, 12, 21, 8, 0, 0, DateTimeKind.Utc),
            Parks = new[]
            {
                new ParkOpeningHoursExpiredDigestEntry
                {
                    ParkId = "park-1",
                    ParkName = "Parc <Exemple>",
                    CountryCode = "FR",
                    LastDate = new DateOnly(2026, 12, 20),
                    CoverageEndDate = new DateOnly(2026, 12, 20),
                    DaysSinceCoverageEnded = 1,
                    LastVerifiedAtUtc = new DateTime(2026, 11, 2, 10, 0, 0, DateTimeKind.Utc),
                },
                new ParkOpeningHoursExpiredDigestEntry
                {
                    ParkId = "park-2",
                    ParkName = "Second Parc",
                    CountryCode = "BE",
                    LastDate = new DateOnly(2027, 1, 31),
                    CoverageEndDate = new DateOnly(2026, 11, 30),
                    DaysSinceCoverageEnded = 21,
                    LastVerifiedAtUtc = null,
                },
            },
        };

        await service.NotifyExpiredDigestAsync(digest, CancellationToken.None);

        Assert.NotNull(message);
        Assert.Equal("admin@amusement-parks.fun", message!.To);
        Assert.Contains("Récapitulatif hebdomadaire des horaires expirés", message.Subject);
        Assert.Contains("Parc &lt;Exemple&gt; (FR)", message.HtmlBody);
        Assert.DoesNotContain("Parc <Exemple>", message.HtmlBody);
        Assert.Contains("Second Parc (BE)", message.HtmlBody);
        Assert.Contains("2026-12-20", message.HtmlBody);
        Assert.Contains("2026-11-30", message.HtmlBody);
        Assert.NotNull(message.TextBody);
        Assert.Contains("Parc <Exemple> (FR)", message.TextBody);
        Assert.Contains("Second Parc (BE)", message.TextBody);
        Assert.Contains("21 j sans couverture", message.TextBody);
        emailSender.VerifyAll();
    }

    [Fact]
    public async Task NotifyExpiredDigestAsync_ShouldRenderMissingHoursSectionWithEscapingAndTextAlternative()
    {
        EmailMessage? message = null;
        Mock<IEmailSender> emailSender = new Mock<IEmailSender>(MockBehavior.Strict);
        emailSender
            .Setup(sender => sender.SendAsync(It.IsAny<EmailMessage>(), It.IsAny<CancellationToken>()))
            .Callback<EmailMessage, CancellationToken>((captured, _) => message = captured)
            .Returns(Task.CompletedTask);
        ParkOpeningHoursNotificationEmailService service = CreateService(emailSender.Object, digestEnabled: true);

        ParkOpeningHoursExpiredDigest digest = new ParkOpeningHoursExpiredDigest
        {
            SentAtUtc = new DateTime(2026, 12, 21, 8, 0, 0, DateTimeKind.Utc),
            Parks = new[]
            {
                new ParkOpeningHoursExpiredDigestEntry
                {
                    ParkId = "park-1",
                    ParkName = "Parc Exemple",
                    CountryCode = "FR",
                    LastDate = new DateOnly(2026, 12, 20),
                    CoverageEndDate = new DateOnly(2026, 12, 20),
                    DaysSinceCoverageEnded = 1,
                },
            },
            ParksWithoutDatedHours = new[]
            {
                new ParkOpeningHoursExpiredDigestMissingHoursEntry
                {
                    ParkId = "park-2",
                    ParkName = "Parc <Hebdo>",
                    CountryCode = "FR",
                    Kind = ParkOpeningHoursMissingHoursKind.WeeklyRulesOnly,
                },
                new ParkOpeningHoursExpiredDigestMissingHoursEntry
                {
                    ParkId = "park-3",
                    ParkName = "Parc Vide",
                    CountryCode = "BE",
                    Kind = ParkOpeningHoursMissingHoursKind.None,
                },
            },
        };

        await service.NotifyExpiredDigestAsync(digest, CancellationToken.None);

        Assert.NotNull(message);
        Assert.Equal("admin@amusement-parks.fun", message!.To);
        // Le moteur de template encode le HTML avec WebUtility.HtmlEncode : les accents
        // y deviennent des entités numériques (&#233; pour é, &#232; pour è). Les
        // assertions HTML ci-dessous utilisent donc ces formes encodées ; le texte
        // brut, lui, conserve les accents tels quels.
        Assert.Contains("Parc Exemple (FR)", message.HtmlBody);
        Assert.Contains("Aucun horaire dat&#233;", message.HtmlBody);
        Assert.Contains("Parc &lt;Hebdo&gt; (FR)", message.HtmlBody);
        Assert.DoesNotContain("Parc <Hebdo>", message.HtmlBody);
        Assert.Contains("R&#232;gle hebdomadaire seule", message.HtmlBody);
        Assert.Contains("Parc Vide (BE)", message.HtmlBody);
        Assert.Contains("Aucun horaire renseign&#233;", message.HtmlBody);
        Assert.NotNull(message.TextBody);
        Assert.Contains("Aucun horaire daté", message.TextBody);
        Assert.Contains("Parc <Hebdo> (FR) : Règle hebdomadaire seule", message.TextBody);
        Assert.Contains("Parc Vide (BE) : Aucun horaire renseigné", message.TextBody);
        emailSender.VerifyAll();
    }

    [Fact]
    public async Task NotifyExpiredDigestAsync_WhenOnlyMissingHoursParks_ShouldSend()
    {
        EmailMessage? message = null;
        Mock<IEmailSender> emailSender = new Mock<IEmailSender>(MockBehavior.Strict);
        emailSender
            .Setup(sender => sender.SendAsync(It.IsAny<EmailMessage>(), It.IsAny<CancellationToken>()))
            .Callback<EmailMessage, CancellationToken>((captured, _) => message = captured)
            .Returns(Task.CompletedTask);
        ParkOpeningHoursNotificationEmailService service = CreateService(emailSender.Object, digestEnabled: true);

        ParkOpeningHoursExpiredDigest digest = new ParkOpeningHoursExpiredDigest
        {
            SentAtUtc = new DateTime(2026, 12, 21, 8, 0, 0, DateTimeKind.Utc),
            Parks = Array.Empty<ParkOpeningHoursExpiredDigestEntry>(),
            ParksWithoutDatedHours = new[]
            {
                new ParkOpeningHoursExpiredDigestMissingHoursEntry
                {
                    ParkId = "park-1",
                    ParkName = "Parc Sans Dates",
                    CountryCode = "FR",
                    Kind = ParkOpeningHoursMissingHoursKind.None,
                },
            },
        };

        await service.NotifyExpiredDigestAsync(digest, CancellationToken.None);

        Assert.NotNull(message);
        Assert.Contains("Récapitulatif hebdomadaire des horaires expirés", message!.Subject);
        Assert.Contains("Aucun horaire dat&#233;", message.HtmlBody);
        Assert.Contains("Parc Sans Dates (FR)", message.HtmlBody);
        Assert.NotNull(message.TextBody);
        Assert.Contains("Parc Sans Dates (FR) : Aucun horaire renseigné", message.TextBody);
        emailSender.VerifyAll();
    }

    [Fact]
    public async Task NotifyExpiredDigestAsync_WhenDisabled_ShouldNotSend()
    {
        Mock<IEmailSender> emailSender = new Mock<IEmailSender>(MockBehavior.Strict);
        ParkOpeningHoursNotificationEmailService service = CreateService(emailSender.Object, digestEnabled: false);

        await service.NotifyExpiredDigestAsync(CreateDigestWithOnePark(), CancellationToken.None);

        emailSender.VerifyNoOtherCalls();
    }

    [Fact]
    public async Task NotifyExpiredDigestAsync_WhenDigestIsEmpty_ShouldNotSend()
    {
        Mock<IEmailSender> emailSender = new Mock<IEmailSender>(MockBehavior.Strict);
        ParkOpeningHoursNotificationEmailService service = CreateService(emailSender.Object, digestEnabled: true);

        await service.NotifyExpiredDigestAsync(new ParkOpeningHoursExpiredDigest
        {
            SentAtUtc = new DateTime(2026, 12, 21, 8, 0, 0, DateTimeKind.Utc),
            Parks = Array.Empty<ParkOpeningHoursExpiredDigestEntry>(),
        }, CancellationToken.None);

        emailSender.VerifyNoOtherCalls();
    }

    private static ParkOpeningHoursExpiredDigest CreateDigestWithOnePark()
    {
        return new ParkOpeningHoursExpiredDigest
        {
            SentAtUtc = new DateTime(2026, 12, 21, 8, 0, 0, DateTimeKind.Utc),
            Parks = new[]
            {
                new ParkOpeningHoursExpiredDigestEntry
                {
                    ParkId = "park-1",
                    ParkName = "Parc Exemple",
                    CountryCode = "FR",
                    LastDate = new DateOnly(2026, 12, 20),
                    CoverageEndDate = new DateOnly(2026, 12, 20),
                    DaysSinceCoverageEnded = 1,
                },
            },
        };
    }

    private static ParkOpeningHoursNotificationEmailService CreateService(IEmailSender emailSender, bool digestEnabled)
    {
        return new ParkOpeningHoursNotificationEmailService(
            emailSender,
            new EmailNotificationSettings
            {
                AdminAddress = "admin@amusement-parks.fun",
                OpeningHoursExpiredDigestEnabled = digestEnabled,
            },
            new BrandedEmailTemplateRenderer(),
            new Mock<ILogger<ParkOpeningHoursNotificationEmailService>>().Object);
    }
}
