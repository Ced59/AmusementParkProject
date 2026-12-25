namespace AmusementPark.Application.Features.ParkOpeningHours.Ports;

public sealed class ParkOpeningHoursExpiredDigestEntry
{
    public string ParkId { get; init; } = string.Empty;

    public string ParkName { get; init; } = string.Empty;

    public string? CountryCode { get; init; }

    public DateOnly LastDate { get; init; }

    public DateOnly CoverageEndDate { get; init; }

    public int DaysSinceCoverageEnded { get; init; }

    public DateTime? LastVerifiedAtUtc { get; init; }
}
