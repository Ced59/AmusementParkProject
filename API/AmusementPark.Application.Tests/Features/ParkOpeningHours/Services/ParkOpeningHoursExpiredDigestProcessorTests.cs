using AmusementPark.Application.Features.ParkOpeningHours.Ports;
using AmusementPark.Application.Features.ParkOpeningHours.Services;
using AmusementPark.Application.Features.Parks.Ports;
using AmusementPark.Core.Domain.Parks;
using Moq;
using Xunit;

namespace AmusementPark.Application.Tests.Features.ParkOpeningHours.Services;

public sealed class ParkOpeningHoursExpiredDigestProcessorTests
{
    private static readonly DateTime ReferenceUtcNow = new DateTime(2026, 6, 29, 10, 0, 0, DateTimeKind.Utc);

    [Fact]
    public async Task ProcessAsync_ShouldIncludeOnlyVisibleOperatingParksWithEndedCoverage()
    {
        ParkOpeningHoursScheduleSummary expired = CreateSummary(
            "park-expired",
            new DateOnly(2026, 6, 28),
            new ParkOpeningHoursCoverageSegmentSummary { StartDate = new DateOnly(2026, 6, 1), EndDate = new DateOnly(2026, 6, 28) });
        ParkOpeningHoursScheduleSummary holed = CreateSummary(
            "park-holed",
            new DateOnly(2026, 7, 31),
            new ParkOpeningHoursCoverageSegmentSummary { StartDate = new DateOnly(2026, 6, 1), EndDate = new DateOnly(2026, 6, 20) },
            new ParkOpeningHoursCoverageSegmentSummary { StartDate = new DateOnly(2026, 7, 10), EndDate = new DateOnly(2026, 7, 31) });
        ParkOpeningHoursScheduleSummary hidden = CreateSummary(
            "park-hidden",
            new DateOnly(2026, 6, 28),
            new ParkOpeningHoursCoverageSegmentSummary { StartDate = new DateOnly(2026, 6, 1), EndDate = new DateOnly(2026, 6, 28) });
        ParkOpeningHoursScheduleSummary closed = CreateSummary(
            "park-closed",
            new DateOnly(2026, 6, 28),
            new ParkOpeningHoursCoverageSegmentSummary { StartDate = new DateOnly(2026, 6, 1), EndDate = new DateOnly(2026, 6, 28) });
        ParkOpeningHoursScheduleSummary needsUpdate = CreateSummary(
            "park-needs-update",
            new DateOnly(2026, 7, 28),
            new ParkOpeningHoursCoverageSegmentSummary { StartDate = new DateOnly(2026, 6, 1), EndDate = new DateOnly(2026, 7, 28) });
        ParkOpeningHoursScheduleSummary upToDate = CreateSummary(
            "park-up-to-date",
            new DateOnly(2026, 9, 30),
            new ParkOpeningHoursCoverageSegmentSummary { StartDate = new DateOnly(2026, 6, 1), EndDate = new DateOnly(2026, 9, 30) });
        ParkOpeningHoursScheduleSummary notConfigured = new ParkOpeningHoursScheduleSummary
        {
            ParkId = "park-empty",
            TimeZoneId = "Europe/Paris",
            HasScheduleData = false,
            UpdatedAtUtc = ReferenceUtcNow,
        };

        Dictionary<string, Park> parksById = new Dictionary<string, Park>(StringComparer.Ordinal)
        {
            ["park-expired"] = new Park { Id = "park-expired", Name = "Expired Park", CountryCode = "FR", IsVisible = true, Status = ParkStatus.Operating },
            ["park-holed"] = new Park { Id = "park-holed", Name = "Holed Park", CountryCode = "BE", IsVisible = true, Status = ParkStatus.Operating },
            ["park-hidden"] = new Park { Id = "park-hidden", Name = "Hidden Park", CountryCode = "FR", IsVisible = false, Status = ParkStatus.Operating },
            ["park-closed"] = new Park { Id = "park-closed", Name = "Closed Park", CountryCode = "FR", IsVisible = true, Status = ParkStatus.ClosedDefinitively },
            ["park-needs-update"] = new Park { Id = "park-needs-update", Name = "Needs Update Park", CountryCode = "FR", IsVisible = true, Status = ParkStatus.Operating },
            ["park-up-to-date"] = new Park { Id = "park-up-to-date", Name = "Up To Date Park", CountryCode = "FR", IsVisible = true, Status = ParkStatus.Operating },
        };

        ParkOpeningHoursExpiredDigestProcessorTestContext context = CreateContext(
            new[] { expired, holed, hidden, closed, needsUpdate, upToDate, notConfigured },
            parksById,
            latestSentAtUtc: null);

        bool sent = await context.Processor.ProcessAsync(ReferenceUtcNow, CancellationToken.None);

        Assert.True(sent);
        Assert.NotNull(context.SentDigest);
        Assert.Equal(ReferenceUtcNow, context.SentDigest!.SentAtUtc);
        List<ParkOpeningHoursExpiredDigestEntry> entries = context.SentDigest.Parks.ToList();
        Assert.Equal(2, entries.Count);
        Assert.Equal("park-holed", entries[0].ParkId);
        Assert.Equal(new DateOnly(2026, 6, 20), entries[0].CoverageEndDate);
        Assert.Equal(new DateOnly(2026, 7, 31), entries[0].LastDate);
        Assert.Equal(9, entries[0].DaysSinceCoverageEnded);
        Assert.Equal("BE", entries[0].CountryCode);
        Assert.Equal("park-expired", entries[1].ParkId);
        Assert.Equal(new DateOnly(2026, 6, 28), entries[1].CoverageEndDate);
        Assert.Equal(1, entries[1].DaysSinceCoverageEnded);
        Assert.NotNull(context.RecordedDigest);
        Assert.Equal(2, context.RecordedDigest!.Parks.Count);
        context.DigestRepository.Verify(repository => repository.RecordSentAsync(It.IsAny<ParkOpeningHoursExpiredDigest>(), It.IsAny<CancellationToken>()), Times.Once);
    }

    [Fact]
    public async Task ProcessAsync_WhenLatestDigestIsLessThanSevenDaysOld_ShouldNotSend()
    {
        ParkOpeningHoursExpiredDigestProcessorTestContext context = CreateContext(
            Array.Empty<ParkOpeningHoursScheduleSummary>(),
            new Dictionary<string, Park>(StringComparer.Ordinal),
            latestSentAtUtc: ReferenceUtcNow.AddDays(-3));

        bool sent = await context.Processor.ProcessAsync(ReferenceUtcNow, CancellationToken.None);

        Assert.False(sent);
        Assert.Null(context.SentDigest);
        context.NotificationService.Verify(
            service => service.NotifyExpiredDigestAsync(It.IsAny<ParkOpeningHoursExpiredDigest>(), It.IsAny<CancellationToken>()),
            Times.Never);
        context.DigestRepository.Verify(
            repository => repository.RecordSentAsync(It.IsAny<ParkOpeningHoursExpiredDigest>(), It.IsAny<CancellationToken>()),
            Times.Never);
    }

    [Fact]
    public async Task ProcessAsync_WhenLatestDigestIsMoreThanSevenDaysOld_ShouldSend()
    {
        ParkOpeningHoursScheduleSummary expired = CreateSummary(
            "park-expired",
            new DateOnly(2026, 6, 28),
            new ParkOpeningHoursCoverageSegmentSummary { StartDate = new DateOnly(2026, 6, 1), EndDate = new DateOnly(2026, 6, 28) });
        Dictionary<string, Park> parksById = new Dictionary<string, Park>(StringComparer.Ordinal)
        {
            ["park-expired"] = new Park { Id = "park-expired", Name = "Expired Park", CountryCode = "FR", IsVisible = true, Status = ParkStatus.Operating },
        };
        ParkOpeningHoursExpiredDigestProcessorTestContext context = CreateContext(new[] { expired }, parksById, latestSentAtUtc: ReferenceUtcNow.AddDays(-8));

        bool sent = await context.Processor.ProcessAsync(ReferenceUtcNow, CancellationToken.None);

        Assert.True(sent);
        Assert.NotNull(context.SentDigest);
        Assert.Single(context.SentDigest!.Parks);
    }

    [Fact]
    public async Task ProcessAsync_WhenParkStatusChangedBetweenDigests_ShouldExcludeItFromNextDigest()
    {
        ParkOpeningHoursScheduleSummary expired = CreateSummary(
            "park-expired",
            new DateOnly(2026, 6, 28),
            new ParkOpeningHoursCoverageSegmentSummary { StartDate = new DateOnly(2026, 6, 1), EndDate = new DateOnly(2026, 6, 28) });
        Park park = new Park { Id = "park-expired", Name = "Expired Park", CountryCode = "FR", IsVisible = true, Status = ParkStatus.Operating };
        Dictionary<string, Park> parksById = new Dictionary<string, Park>(StringComparer.Ordinal)
        {
            ["park-expired"] = park,
        };
        ParkOpeningHoursExpiredDigestProcessorTestContext context = CreateContext(new[] { expired }, parksById, latestSentAtUtc: null);

        bool firstSent = await context.Processor.ProcessAsync(ReferenceUtcNow, CancellationToken.None);

        Assert.True(firstSent);
        Assert.Single(context.SentDigest!.Parks);

        park.Status = ParkStatus.TemporarilyClosed;
        context.DigestRepository
            .Setup(repository => repository.GetLatestSentAtUtcAsync(It.IsAny<CancellationToken>()))
            .ReturnsAsync(ReferenceUtcNow);
        context.SentDigest = null;

        bool secondSent = await context.Processor.ProcessAsync(ReferenceUtcNow.AddDays(7), CancellationToken.None);

        Assert.False(secondSent);
        Assert.Null(context.SentDigest);
        context.NotificationService.Verify(
            service => service.NotifyExpiredDigestAsync(It.IsAny<ParkOpeningHoursExpiredDigest>(), It.IsAny<CancellationToken>()),
            Times.Once);
    }

    [Fact]
    public async Task ProcessAsync_WhenNoParkMatches_ShouldNotSendNorRecord()
    {
        ParkOpeningHoursScheduleSummary upToDate = CreateSummary(
            "park-up-to-date",
            new DateOnly(2026, 9, 30),
            new ParkOpeningHoursCoverageSegmentSummary { StartDate = new DateOnly(2026, 6, 1), EndDate = new DateOnly(2026, 9, 30) });
        Dictionary<string, Park> parksById = new Dictionary<string, Park>(StringComparer.Ordinal)
        {
            ["park-up-to-date"] = new Park { Id = "park-up-to-date", Name = "Up To Date Park", CountryCode = "FR", IsVisible = true, Status = ParkStatus.Operating },
        };
        ParkOpeningHoursExpiredDigestProcessorTestContext context = CreateContext(new[] { upToDate }, parksById, latestSentAtUtc: null);

        bool sent = await context.Processor.ProcessAsync(ReferenceUtcNow, CancellationToken.None);

        Assert.False(sent);
        Assert.Null(context.SentDigest);
        context.DigestRepository.Verify(
            repository => repository.RecordSentAsync(It.IsAny<ParkOpeningHoursExpiredDigest>(), It.IsAny<CancellationToken>()),
            Times.Never);
    }

    private static ParkOpeningHoursExpiredDigestProcessorTestContext CreateContext(
        IReadOnlyCollection<ParkOpeningHoursScheduleSummary> summaries,
        IReadOnlyDictionary<string, Park> parksById,
        DateTime? latestSentAtUtc)
    {
        ParkOpeningHoursExpiredDigestProcessorTestContext context = new ParkOpeningHoursExpiredDigestProcessorTestContext();

        Dictionary<string, ParkOpeningHoursScheduleSummary> summariesByParkId = summaries
            .GroupBy(static summary => summary.ParkId, StringComparer.Ordinal)
            .ToDictionary(static group => group.Key, static group => group.First(), StringComparer.Ordinal);

        Mock<IParkOpeningHoursRepository> openingHoursRepository = new Mock<IParkOpeningHoursRepository>(MockBehavior.Strict);
        openingHoursRepository
            .Setup(repository => repository.GetConfiguredSummariesAsync(It.IsAny<CancellationToken>()))
            .ReturnsAsync(summaries);
        openingHoursRepository
            .Setup(repository => repository.GetSummariesByParkIdsAsync(It.IsAny<IReadOnlyCollection<string>>(), It.IsAny<CancellationToken>()))
            .ReturnsAsync((IReadOnlyCollection<string> ids, CancellationToken _) => ids
                .Where(summariesByParkId.ContainsKey)
                .ToDictionary(id => id, id => summariesByParkId[id], StringComparer.Ordinal));

        Mock<IParkRepository> parkRepository = new Mock<IParkRepository>(MockBehavior.Strict);
        parkRepository
            .Setup(repository => repository.GetByIdsAsync(It.IsAny<IEnumerable<string>>(), It.IsAny<CancellationToken>()))
            .ReturnsAsync((IEnumerable<string> ids, CancellationToken _) => ids
                .Where(parksById.ContainsKey)
                .Select(id => parksById[id])
                .ToList());
        parkRepository
            .Setup(repository => repository.GetVisibleParkIdsAsync(It.IsAny<CancellationToken>()))
            .ReturnsAsync(() => parksById.Values
                .Where(static park => park.IsVisible)
                .Select(static park => park.Id!)
                .ToList());

        context.DigestRepository
            .Setup(repository => repository.GetLatestSentAtUtcAsync(It.IsAny<CancellationToken>()))
            .ReturnsAsync(latestSentAtUtc);
        context.DigestRepository
            .Setup(repository => repository.HasAnySendWithParksWithoutDatedHoursSectionAsync(It.IsAny<CancellationToken>()))
            .ReturnsAsync(true);
        context.DigestRepository
            .Setup(repository => repository.RecordSentAsync(It.IsAny<ParkOpeningHoursExpiredDigest>(), It.IsAny<CancellationToken>()))
            .Callback<ParkOpeningHoursExpiredDigest, CancellationToken>((digest, _) => context.RecordedDigest = digest)
            .Returns(Task.CompletedTask);

        context.NotificationService
            .Setup(service => service.NotifyExpiredDigestAsync(It.IsAny<ParkOpeningHoursExpiredDigest>(), It.IsAny<CancellationToken>()))
            .Callback<ParkOpeningHoursExpiredDigest, CancellationToken>((digest, _) => context.SentDigest = digest)
            .Returns(Task.CompletedTask);

        context.Processor = new ParkOpeningHoursExpiredDigestProcessor(
            openingHoursRepository.Object,
            parkRepository.Object,
            new ParkOpeningHoursAdminStatusResolver(),
            context.NotificationService.Object,
            context.DigestRepository.Object);
        return context;
    }

    private static ParkOpeningHoursScheduleSummary CreateSummary(
        string parkId,
        DateOnly lastDate,
        params ParkOpeningHoursCoverageSegmentSummary[] segments)
    {
        return new ParkOpeningHoursScheduleSummary
        {
            ParkId = parkId,
            TimeZoneId = "Europe/Paris",
            FirstDate = segments.Length > 0 ? segments[0].StartDate : lastDate,
            LastDate = lastDate,
            LastVerifiedAtUtc = new DateTime(2026, 6, 15, 8, 0, 0, DateTimeKind.Utc),
            HasScheduleData = true,
            UpdatedAtUtc = ReferenceUtcNow,
            CoverageSegments = segments,
        };
    }

}
