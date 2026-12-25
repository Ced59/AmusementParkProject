using AmusementPark.Application.Features.ParkOpeningHours.Ports;
using AmusementPark.Application.Features.ParkOpeningHours.Services;
using Moq;

namespace AmusementPark.Application.Tests.Features.ParkOpeningHours.Services;

internal sealed class ParkOpeningHoursExpiredDigestProcessorTestContext
{
    public ParkOpeningHoursExpiredDigestProcessor Processor { get; set; } = null!;

    public Mock<IParkOpeningHoursExpiredDigestRepository> DigestRepository { get; } = new Mock<IParkOpeningHoursExpiredDigestRepository>(MockBehavior.Strict);

    public Mock<IParkOpeningHoursNotificationService> NotificationService { get; } = new Mock<IParkOpeningHoursNotificationService>(MockBehavior.Strict);

    public ParkOpeningHoursExpiredDigest? SentDigest { get; set; }

    public ParkOpeningHoursExpiredDigest? RecordedDigest { get; set; }
}
