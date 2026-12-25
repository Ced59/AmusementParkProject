namespace AmusementPark.Application.Features.ParkOpeningHours.Ports;

public sealed class ParkOpeningHoursExpiredDigestLatestSend
{
    public DateTime SentAtUtc { get; init; }

    public int PerimeterVersion { get; init; }
}
