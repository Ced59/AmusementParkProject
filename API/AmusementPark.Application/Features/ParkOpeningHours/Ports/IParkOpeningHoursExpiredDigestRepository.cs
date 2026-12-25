namespace AmusementPark.Application.Features.ParkOpeningHours.Ports;

public interface IParkOpeningHoursExpiredDigestRepository
{
    Task<ParkOpeningHoursExpiredDigestLatestSend?> GetLatestSendAsync(CancellationToken cancellationToken);

    Task RecordSentAsync(ParkOpeningHoursExpiredDigest digest, CancellationToken cancellationToken);
}
