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
