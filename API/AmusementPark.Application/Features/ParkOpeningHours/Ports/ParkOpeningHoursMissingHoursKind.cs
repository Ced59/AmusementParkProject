namespace AmusementPark.Application.Features.ParkOpeningHours.Ports;

/// <summary>
/// Describes why a park has no dated opening hours in the weekly digest:
/// either nothing is configured at all, or only weekly rules exist without any dated day.
/// </summary>
public enum ParkOpeningHoursMissingHoursKind
{
    None = 0,

    WeeklyRulesOnly = 1,
}
