namespace AmusementPark.Application.Features.ParkOpeningHours.Ports;

public sealed class ParkOpeningHoursExpiredDigest
{
    /// <summary>
    /// Version of the digest perimeter. Version 1 covered only visible operating parks whose
    /// dated coverage had ended. Version 2 also covers visible operating parks without any
    /// dated opening hours (see <see cref="ParksWithoutDatedHours"/>).
    /// </summary>
    public const int CurrentPerimeterVersion = 2;

    public DateTime SentAtUtc { get; init; }

    public int PerimeterVersion { get; init; } = CurrentPerimeterVersion;

    public IReadOnlyCollection<ParkOpeningHoursExpiredDigestEntry> Parks { get; init; } = Array.Empty<ParkOpeningHoursExpiredDigestEntry>();

    public IReadOnlyCollection<ParkOpeningHoursExpiredDigestMissingHoursEntry> ParksWithoutDatedHours { get; init; } = Array.Empty<ParkOpeningHoursExpiredDigestMissingHoursEntry>();
}
