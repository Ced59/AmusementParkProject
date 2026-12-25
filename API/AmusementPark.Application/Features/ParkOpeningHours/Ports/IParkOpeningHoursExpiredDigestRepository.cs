namespace AmusementPark.Application.Features.ParkOpeningHours.Ports;

public interface IParkOpeningHoursExpiredDigestRepository
{
    Task<DateTime?> GetLatestSentAtUtcAsync(CancellationToken cancellationToken);

    /// <summary>
    /// Whether any recorded send already carries the "no dated hours" section
    /// (schema marker of the 6.2.2 perimeter fix). Drives the one-shot migration
    /// send of that fix; once true, it stays true for good.
    /// </summary>
    Task<bool> HasAnySendWithParksWithoutDatedHoursSectionAsync(CancellationToken cancellationToken);

    Task RecordSentAsync(ParkOpeningHoursExpiredDigest digest, CancellationToken cancellationToken);
}
