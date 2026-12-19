using AmusementPark.Core.Domain.History;
using AmusementPark.Core.Domain.Parks;

namespace AmusementPark.Application.Features.History.Results;

public sealed class StandaloneAttractionHistoryTimelineResult
{
    public HistoryEntityType EntityType { get; init; } = HistoryEntityType.StandaloneAttraction;

    public StandaloneAttraction StandaloneAttraction { get; init; } = new StandaloneAttraction();

    public IReadOnlyCollection<HistoryTimelineEventResult> Events { get; init; } = Array.Empty<HistoryTimelineEventResult>();

    public HistoryTimelinePaginationResult? Pagination { get; init; }

    public IReadOnlyCollection<HistoryTimelinePageRangeResult> PageRanges { get; init; } = Array.Empty<HistoryTimelinePageRangeResult>();

    /// <summary>
    /// Longueurs normalisees cumulees des resumes de tous les evenements de
    /// la chronologie (avant pagination), par langue exacte. Consomme par le
    /// front pour appliquer le predicat de substance SEO partage.
    /// </summary>
    public IReadOnlyDictionary<string, int> SummaryLengthsByLanguage { get; init; } = new Dictionary<string, int>();
}
