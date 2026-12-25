namespace AmusementPark.Application.Features.ParkOpeningHours.Ports;

public interface IParkOpeningHoursExpiredDigestRepository
{
    Task<DateTime?> GetLatestSentAtUtcAsync(CancellationToken cancellationToken);

    Task RecordSentAsync(ParkOpeningHoursExpiredDigest digest, CancellationToken cancellationToken);
}
