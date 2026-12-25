using AmusementPark.Application.Features.ParkOpeningHours.Ports;
using AmusementPark.Application.Features.Parks.Ports;
using AmusementPark.Core.Domain.Parks;

namespace AmusementPark.Application.Features.ParkOpeningHours.Services;

public sealed class ParkOpeningHoursExpiredDigestProcessor
{
    public const int MinimumIntervalDays = 7;

    private readonly IParkOpeningHoursRepository openingHoursRepository;
    private readonly IParkRepository parkRepository;
    private readonly ParkOpeningHoursAdminStatusResolver statusResolver;
    private readonly IParkOpeningHoursNotificationService notificationService;
    private readonly IParkOpeningHoursExpiredDigestRepository digestRepository;

    public ParkOpeningHoursExpiredDigestProcessor(
        IParkOpeningHoursRepository openingHoursRepository,
        IParkRepository parkRepository,
        ParkOpeningHoursAdminStatusResolver statusResolver,
        IParkOpeningHoursNotificationService notificationService,
        IParkOpeningHoursExpiredDigestRepository digestRepository)
    {
        this.openingHoursRepository = openingHoursRepository;
        this.parkRepository = parkRepository;
        this.statusResolver = statusResolver;
        this.notificationService = notificationService;
        this.digestRepository = digestRepository;
    }

    public async Task<bool> ProcessAsync(CancellationToken cancellationToken)
    {
        return await this.ProcessAsync(DateTime.UtcNow, cancellationToken);
    }

    internal async Task<bool> ProcessAsync(DateTime utcNow, CancellationToken cancellationToken)
    {
        if (await this.IsSuppressedByLatestSendAsync(utcNow, cancellationToken))
        {
            return false;
        }

        IReadOnlyCollection<ParkOpeningHoursExpiredDigestEntry> entries = await this.BuildEntriesAsync(utcNow, cancellationToken);
        IReadOnlyCollection<ParkOpeningHoursExpiredDigestMissingHoursEntry> missingHoursEntries = await this.BuildMissingHoursEntriesAsync(utcNow, cancellationToken);
        if (entries.Count == 0 && missingHoursEntries.Count == 0)
        {
            return false;
        }

        ParkOpeningHoursExpiredDigest digest = new ParkOpeningHoursExpiredDigest
        {
            SentAtUtc = utcNow,
            Parks = entries,
            ParksWithoutDatedHours = missingHoursEntries,
        };

        await this.notificationService.NotifyExpiredDigestAsync(digest, cancellationToken);
        await this.digestRepository.RecordSentAsync(digest, cancellationToken);
        return true;
    }

    private async Task<bool> IsSuppressedByLatestSendAsync(DateTime utcNow, CancellationToken cancellationToken)
    {
        DateTime? latestSentAtUtc = await this.digestRepository.GetLatestSentAtUtcAsync(cancellationToken);
        if (!latestSentAtUtc.HasValue || latestSentAtUtc.Value <= utcNow.AddDays(-MinimumIntervalDays))
        {
            return false;
        }

        // One-shot migration tied to the 6.2.1 perimeter fix: a recent send that predates
        // the "no dated hours" section must not suppress the first corrected digest.
        // Once a corrected send is recorded, this returns true forever and only the
        // weekly cadence and the minimum interval govern, as in 6.2.0.
        return await this.digestRepository.HasAnySendWithParksWithoutDatedHoursSectionAsync(cancellationToken);
    }

    private async Task<IReadOnlyCollection<ParkOpeningHoursExpiredDigestMissingHoursEntry>> BuildMissingHoursEntriesAsync(DateTime utcNow, CancellationToken cancellationToken)
    {
        IReadOnlyCollection<string> visibleParkIds = await this.parkRepository.GetVisibleParkIdsAsync(cancellationToken);
        List<string> parkIds = visibleParkIds
            .Where(static parkId => !string.IsNullOrWhiteSpace(parkId))
            .Distinct(StringComparer.Ordinal)
            .ToList();
        if (parkIds.Count == 0)
        {
            return Array.Empty<ParkOpeningHoursExpiredDigestMissingHoursEntry>();
        }

        IReadOnlyCollection<Park> parks = await this.parkRepository.GetByIdsAsync(parkIds, cancellationToken);
        List<Park> operatingVisibleParks = parks
            .Where(static park => !string.IsNullOrWhiteSpace(park.Id) && park.IsVisible && park.Status == ParkStatus.Operating)
            .ToList();
        if (operatingVisibleParks.Count == 0)
        {
            return Array.Empty<ParkOpeningHoursExpiredDigestMissingHoursEntry>();
        }

        List<string> operatingVisibleParkIds = operatingVisibleParks
            .Select(static park => park.Id!)
            .ToList();
        IReadOnlyDictionary<string, ParkOpeningHoursScheduleSummary> summariesByParkId = await this.openingHoursRepository.GetSummariesByParkIdsAsync(operatingVisibleParkIds, cancellationToken);

        List<ParkOpeningHoursExpiredDigestMissingHoursEntry> entries = new List<ParkOpeningHoursExpiredDigestMissingHoursEntry>();
        foreach (Park park in operatingVisibleParks)
        {
            summariesByParkId.TryGetValue(park.Id!, out ParkOpeningHoursScheduleSummary? summary);
            if (this.statusResolver.Resolve(summary, utcNow) != ParkOpeningHoursAdminStatus.NotConfigured)
            {
                continue;
            }

            ParkOpeningHoursExpiredDigestMissingHoursEntry entry = new ParkOpeningHoursExpiredDigestMissingHoursEntry
            {
                ParkId = park.Id!,
                ParkName = string.IsNullOrWhiteSpace(park.Name) ? park.Id! : park.Name!,
                CountryCode = park.CountryCode,
                Kind = summary is not null && summary.HasWeeklyRules
                    ? ParkOpeningHoursMissingHoursKind.WeeklyRulesOnly
                    : ParkOpeningHoursMissingHoursKind.None,
            };
            entries.Add(entry);
        }

        return entries
            .OrderBy(static entry => entry.ParkName, StringComparer.OrdinalIgnoreCase)
            .ToList();
    }

    private async Task<IReadOnlyCollection<ParkOpeningHoursExpiredDigestEntry>> BuildEntriesAsync(DateTime utcNow, CancellationToken cancellationToken)
    {
        IReadOnlyCollection<ParkOpeningHoursScheduleSummary> summaries = await this.openingHoursRepository.GetConfiguredSummariesAsync(cancellationToken);
        List<ParkOpeningHoursScheduleSummary> candidates = summaries
            .Where(summary => this.IsCoverageEnded(summary, utcNow))
            .ToList();
        if (candidates.Count == 0)
        {
            return Array.Empty<ParkOpeningHoursExpiredDigestEntry>();
        }

        List<string> parkIds = candidates
            .Select(static summary => summary.ParkId)
            .Where(static parkId => !string.IsNullOrWhiteSpace(parkId))
            .Distinct(StringComparer.Ordinal)
            .ToList();
        IReadOnlyCollection<Park> parks = await this.parkRepository.GetByIdsAsync(parkIds, cancellationToken);
        Dictionary<string, Park> parksById = parks
            .Where(static park => !string.IsNullOrWhiteSpace(park.Id))
            .ToDictionary(static park => park.Id!, StringComparer.Ordinal);

        List<ParkOpeningHoursExpiredDigestEntry> entries = new List<ParkOpeningHoursExpiredDigestEntry>();
        foreach (ParkOpeningHoursScheduleSummary summary in candidates)
        {
            if (!parksById.TryGetValue(summary.ParkId, out Park? park))
            {
                continue;
            }

            if (!park.IsVisible || park.Status != ParkStatus.Operating)
            {
                continue;
            }

            DateOnly localToday = this.statusResolver.ResolveLocalDate(summary.TimeZoneId, utcNow);
            DateOnly coverageEndDate = this.ResolveCoverageEndDate(summary, localToday);
            ParkOpeningHoursExpiredDigestEntry entry = new ParkOpeningHoursExpiredDigestEntry
            {
                ParkId = summary.ParkId,
                ParkName = string.IsNullOrWhiteSpace(park.Name) ? summary.ParkId : park.Name!,
                CountryCode = park.CountryCode,
                LastDate = summary.LastDate!.Value,
                CoverageEndDate = coverageEndDate,
                DaysSinceCoverageEnded = Math.Max(0, localToday.DayNumber - coverageEndDate.DayNumber),
                LastVerifiedAtUtc = summary.LastVerifiedAtUtc,
            };
            entries.Add(entry);
        }

        return entries
            .OrderBy(static entry => entry.CoverageEndDate)
            .ThenBy(static entry => entry.ParkName, StringComparer.OrdinalIgnoreCase)
            .ToList();
    }

    private bool IsCoverageEnded(ParkOpeningHoursScheduleSummary summary, DateTime utcNow)
    {
        if (!summary.HasScheduleData || !summary.LastDate.HasValue)
        {
            return false;
        }

        ParkOpeningHoursAdminCoverage coverage = this.statusResolver.ResolveCoverage(summary, utcNow);
        return coverage.CompleteForDays.HasValue && coverage.CompleteForDays.Value == 0;
    }

    private DateOnly ResolveCoverageEndDate(ParkOpeningHoursScheduleSummary summary, DateOnly localToday)
    {
        ParkOpeningHoursCoverageSegmentSummary? lastEndedSegment = summary.CoverageSegments
            .Where(segment => segment.EndDate < localToday)
            .OrderByDescending(static segment => segment.EndDate)
            .FirstOrDefault();
        if (lastEndedSegment is not null)
        {
            return lastEndedSegment.EndDate;
        }

        return summary.LastDate!.Value;
    }
}
