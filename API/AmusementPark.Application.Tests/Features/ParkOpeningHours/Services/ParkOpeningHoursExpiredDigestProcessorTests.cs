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
        Assert.Empty(context.SentDigest.ParksWithoutDatedHours);
        Assert.NotNull(context.RecordedDigest);
        Assert.Equal(2, context.RecordedDigest!.Parks.Count);
        context.DigestRepository.Verify(repository => repository.RecordSentAsync(It.IsAny<ParkOpeningHoursExpiredDigest>(), It.IsAny<CancellationToken>()), Times.Once);
    }

    [Fact]
    public async Task ProcessAsync_ShouldIncludeVisibleOperatingParksWithoutDatedHoursWithTheirKind()
    {
        ParkOpeningHoursScheduleSummary weeklyRulesOnly = new ParkOpeningHoursScheduleSummary
        {
            ParkId = "park-weekly-only",
            TimeZoneId = "Europe/Paris",
            HasScheduleData = true,
            HasWeeklyRules = true,
            UpdatedAtUtc = ReferenceUtcNow,
        };
        ParkOpeningHoursScheduleSummary emptySchedule = new ParkOpeningHoursScheduleSummary
        {
            ParkId = "park-empty-schedule",
            TimeZoneId = "Europe/Paris",
            HasScheduleData = false,
            UpdatedAtUtc = ReferenceUtcNow,
        };
        Dictionary<string, Park> parksById = new Dictionary<string, Park>(StringComparer.Ordinal)
        {
            ["park-weekly-only"] = new Park { Id = "park-weekly-only", Name = "Weekly Only Park", CountryCode = "FR", IsVisible = true, Status = ParkStatus.Operating },
            ["park-no-schedule"] = new Park { Id = "park-no-schedule", Name = "No Schedule Park", CountryCode = "FR", IsVisible = true, Status = ParkStatus.Operating },
            ["park-empty-schedule"] = new Park { Id = "park-empty-schedule", Name = "Empty Schedule Park", CountryCode = "BE", IsVisible = true, Status = ParkStatus.Operating },
            ["park-hidden-empty"] = new Park { Id = "park-hidden-empty", Name = "Hidden Empty Park", CountryCode = "FR", IsVisible = false, Status = ParkStatus.Operating },
            ["park-closed-empty"] = new Park { Id = "park-closed-empty", Name = "Closed Empty Park", CountryCode = "FR", IsVisible = true, Status = ParkStatus.ClosedDefinitively },
        };
        ParkOpeningHoursExpiredDigestProcessorTestContext context = CreateContext(
            new[] { weeklyRulesOnly, emptySchedule },
            parksById,
            latestSentAtUtc: null);

        bool sent = await context.Processor.ProcessAsync(ReferenceUtcNow, CancellationToken.None);

        Assert.True(sent);
        Assert.NotNull(context.SentDigest);
        Assert.Empty(context.SentDigest!.Parks);
        List<ParkOpeningHoursExpiredDigestMissingHoursEntry> missingEntries = context.SentDigest.ParksWithoutDatedHours.ToList();
        Assert.Equal(3, missingEntries.Count);
        ParkOpeningHoursExpiredDigestMissingHoursEntry weeklyOnlyEntry = missingEntries.Single(entry => entry.ParkId == "park-weekly-only");
        Assert.Equal("Weekly Only Park", weeklyOnlyEntry.ParkName);
        Assert.Equal("FR", weeklyOnlyEntry.CountryCode);
        Assert.Equal(ParkOpeningHoursMissingHoursKind.WeeklyRulesOnly, weeklyOnlyEntry.Kind);
        ParkOpeningHoursExpiredDigestMissingHoursEntry noScheduleEntry = missingEntries.Single(entry => entry.ParkId == "park-no-schedule");
        Assert.Equal(ParkOpeningHoursMissingHoursKind.None, noScheduleEntry.Kind);
        ParkOpeningHoursExpiredDigestMissingHoursEntry emptyScheduleEntry = missingEntries.Single(entry => entry.ParkId == "park-empty-schedule");
        Assert.Equal(ParkOpeningHoursMissingHoursKind.None, emptyScheduleEntry.Kind);
        Assert.NotNull(context.RecordedDigest);
        Assert.Equal(3, context.RecordedDigest!.ParksWithoutDatedHours.Count);
    }

    [Fact]
    public async Task ProcessAsync_WhenLatestDigestIsLessThanSevenDaysOldAndCorrectedSendRecorded_ShouldNotSend()
    {
        ParkOpeningHoursExpiredDigestProcessorTestContext context = CreateContext(
            Array.Empty<ParkOpeningHoursScheduleSummary>(),
            new Dictionary<string, Park>(StringComparer.Ordinal),
            latestSentAtUtc: ReferenceUtcNow.AddDays(-3),
            hasSendWithParksWithoutDatedHoursSection: true);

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
    public async Task ProcessAsync_WhenLatestDigestPredatesParksWithoutDatedHoursSection_ShouldSendEvenIfRecent()
    {
        ParkOpeningHoursScheduleSummary expired = CreateSummary(
            "park-expired",
            new DateOnly(2026, 6, 28),
            new ParkOpeningHoursCoverageSegmentSummary { StartDate = new DateOnly(2026, 6, 1), EndDate = new DateOnly(2026, 6, 28) });
        Dictionary<string, Park> parksById = new Dictionary<string, Park>(StringComparer.Ordinal)
        {
            ["park-expired"] = new Park { Id = "park-expired", Name = "Expired Park", CountryCode = "FR", IsVisible = true, Status = ParkStatus.Operating },
        };
        ParkOpeningHoursExpiredDigestProcessorTestContext context = CreateContext(
            new[] { expired },
            parksById,
            latestSentAtUtc: ReferenceUtcNow.AddDays(-3),
            hasSendWithParksWithoutDatedHoursSection: false);

        bool sent = await context.Processor.ProcessAsync(ReferenceUtcNow, CancellationToken.None);

        Assert.True(sent);
        Assert.NotNull(context.SentDigest);
        Assert.Single(context.SentDigest!.Parks);
    }

    [Fact]
    public async Task ProcessAsync_WhenCorrectedSendWasRecordedByTheFix_ShouldNotSendAgainOnRestart()
    {
        Park park = new Park { Id = "park-no-schedule", Name = "No Schedule Park", CountryCode = "FR", IsVisible = true, Status = ParkStatus.Operating };
        Dictionary<string, Park> parksById = new Dictionary<string, Park>(StringComparer.Ordinal)
        {
            ["park-no-schedule"] = park,
        };
        ParkOpeningHoursExpiredDigestProcessorTestContext context = CreateContext(
            Array.Empty<ParkOpeningHoursScheduleSummary>(),
            parksById,
            latestSentAtUtc: ReferenceUtcNow.AddDays(-3),
            hasSendWithParksWithoutDatedHoursSection: false);

        bool firstSent = await context.Processor.ProcessAsync(ReferenceUtcNow, CancellationToken.None);

        Assert.True(firstSent);
        Assert.Single(context.SentDigest!.ParksWithoutDatedHours);

        context.DigestRepository
            .Setup(repository => repository.GetLatestSentAtUtcAsync(It.IsAny<CancellationToken>()))
            .ReturnsAsync(ReferenceUtcNow);
        context.DigestRepository
            .Setup(repository => repository.HasAnySendWithParksWithoutDatedHoursSectionAsync(It.IsAny<CancellationToken>()))
            .ReturnsAsync(true);
        context.SentDigest = null;

        bool secondSent = await context.Processor.ProcessAsync(ReferenceUtcNow.AddDays(1), CancellationToken.None);

        Assert.False(secondSent);
        Assert.Null(context.SentDigest);
        context.NotificationService.Verify(
            service => service.NotifyExpiredDigestAsync(It.IsAny<ParkOpeningHoursExpiredDigest>(), It.IsAny<CancellationToken>()),
            Times.Once);
        context.DigestRepository.Verify(
            repository => repository.RecordSentAsync(It.IsAny<ParkOpeningHoursExpiredDigest>(), It.IsAny<CancellationToken>()),
            Times.Once);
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
        ParkOpeningHoursExpiredDigestProcessorTestContext context = CreateContext(
            new[] { expired },
            parksById,
            latestSentAtUtc: ReferenceUtcNow.AddDays(-8));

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
    public async Task ProcessAsync_WhenParkWithoutDatedHoursStopsOperating_ShouldExcludeItFromNextDigest()
    {
        Park park = new Park { Id = "park-no-schedule", Name = "No Schedule Park", CountryCode = "FR", IsVisible = true, Status = ParkStatus.Operating };
        Dictionary<string, Park> parksById = new Dictionary<string, Park>(StringComparer.Ordinal)
        {
            ["park-no-schedule"] = park,
        };
        ParkOpeningHoursExpiredDigestProcessorTestContext context = CreateContext(
            Array.Empty<ParkOpeningHoursScheduleSummary>(),
            parksById,
            latestSentAtUtc: null);

        bool firstSent = await context.Processor.ProcessAsync(ReferenceUtcNow, CancellationToken.None);

        Assert.True(firstSent);
        Assert.Single(context.SentDigest!.ParksWithoutDatedHours);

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
        DateTime? latestSentAtUtc,
        bool hasSendWithParksWithoutDatedHoursSection = true)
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
            .ReturnsAsync(hasSendWithParksWithoutDatedHoursSection);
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
