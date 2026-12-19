using AmusementPark.Core.Domain.Parks;

namespace AmusementPark.Application.Features.ParkZones.Results;

public sealed class ParkZoneListResult
{
    public required ParkZone Zone { get; init; }

    public string? PhotoImageId { get; init; }
}
