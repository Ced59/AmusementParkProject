namespace AmusementPark.Application.Features.ParkOpeningHours.Ports;

public sealed class ParkOpeningHoursExpiredDigestMissingHoursEntry
{
    public string ParkId { get; init; } = string.Empty;

    public string ParkName { get; init; } = string.Empty;

    public string? CountryCode { get; init; }

    public ParkOpeningHoursMissingHoursKind Kind { get; init; }
}
