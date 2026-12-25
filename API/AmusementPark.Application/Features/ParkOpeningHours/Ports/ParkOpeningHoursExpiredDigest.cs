namespace AmusementPark.Application.Features.ParkOpeningHours.Ports;

public sealed class ParkOpeningHoursExpiredDigest
{
    public DateTime SentAtUtc { get; init; }

    public IReadOnlyCollection<ParkOpeningHoursExpiredDigestEntry> Parks { get; init; } = Array.Empty<ParkOpeningHoursExpiredDigestEntry>();

    public IReadOnlyCollection<ParkOpeningHoursExpiredDigestMissingHoursEntry> ParksWithoutDatedHours { get; init; } = Array.Empty<ParkOpeningHoursExpiredDigestMissingHoursEntry>();
}
