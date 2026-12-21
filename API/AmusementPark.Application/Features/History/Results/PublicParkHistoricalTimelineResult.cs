using AmusementPark.Application.Common.Results;
using AmusementPark.Core.Domain.Parks;

namespace AmusementPark.Application.Features.History.Results;

public sealed record PublicParkHistoricalTimelineResult(
    Park Park,
    PagedResult<PublicHistoricalTimelineEntryResult> Page,
    IReadOnlyDictionary<string, string> ZoneNames,
    bool HasDecisionSnapshots,
    IReadOnlyDictionary<string, int>? SummaryLengthsByLanguage = null)
{
    public string? MainImageId { get; init; }
}
