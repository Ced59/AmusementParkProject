using AmusementPark.Core.Domain.History;
using AmusementPark.Core.Domain.Parks;

namespace AmusementPark.Application.Features.Seo.Services;

internal static class HistoryTimelineIndexabilityResolver
{
    public static HistoryTimelineIndexability Resolve(HistorySitemapResolvedData resolvedData)
    {
        Dictionary<string, List<HistoryEvent>> parkEvents = new Dictionary<string, List<HistoryEvent>>(StringComparer.OrdinalIgnoreCase);
        Dictionary<string, List<HistoryEvent>> parentParkItemEvents = new Dictionary<string, List<HistoryEvent>>(StringComparer.OrdinalIgnoreCase);
        Dictionary<string, List<HistoryEvent>> parkItemEvents = new Dictionary<string, List<HistoryEvent>>(StringComparer.OrdinalIgnoreCase);
        Dictionary<string, List<HistoryEvent>> standaloneAttractionEvents = new Dictionary<string, List<HistoryEvent>>(StringComparer.OrdinalIgnoreCase);

        foreach (HistoryEvent historyEvent in resolvedData.Events)
        {
            if (historyEvent.EntityType == HistoryEntityType.Park)
            {
                if (resolvedData.PublicParkById.ContainsKey(historyEvent.OwnerId))
                {
                    AddEvent(parkEvents, historyEvent.OwnerId, historyEvent);
                }

                continue;
            }

            if (historyEvent.EntityType == HistoryEntityType.StandaloneAttraction)
            {
                if (resolvedData.PublicStandaloneAttractionById.ContainsKey(historyEvent.OwnerId))
                {
                    AddEvent(standaloneAttractionEvents, historyEvent.OwnerId, historyEvent);
                }

                continue;
            }

            if (resolvedData.PublicItemById.TryGetValue(historyEvent.OwnerId, out ParkItem? item) &&
                resolvedData.PublicParkById.ContainsKey(item.ParkId))
            {
                AddEvent(parkItemEvents, historyEvent.OwnerId, historyEvent);
            }

            string? parentParkId = ResolveParentParkId(resolvedData, historyEvent);
            if (parentParkId is not null)
            {
                AddEvent(parentParkItemEvents, parentParkId, historyEvent);
            }
        }

        Dictionary<string, IReadOnlyCollection<string>> parkLanguagesById = new Dictionary<string, IReadOnlyCollection<string>>(StringComparer.OrdinalIgnoreCase);
        foreach (string parkId in parkEvents.Keys.Concat(parentParkItemEvents.Keys).Distinct(StringComparer.OrdinalIgnoreCase))
        {
            // Groupe retenu pour le parc, comme le comptage historique : ses
            // propres evenements s'il en a, sinon ceux de ses elements.
            IReadOnlyCollection<HistoryEvent> visibleEvents = parkEvents.TryGetValue(parkId, out List<HistoryEvent>? ownEvents) && ownEvents.Count > 0
                ? ownEvents
                : parentParkItemEvents.GetValueOrDefault(parkId) ?? new List<HistoryEvent>();
            IReadOnlyCollection<string> indexableLanguages = ResolveIndexableLanguages(resolvedData.Languages, visibleEvents);
            if (indexableLanguages.Count > 0)
            {
                parkLanguagesById[parkId] = indexableLanguages;
            }
        }

        return new HistoryTimelineIndexability(
            parkLanguagesById,
            ResolveIndexableLanguagesByOwner(resolvedData.Languages, parkItemEvents),
            ResolveIndexableLanguagesByOwner(resolvedData.Languages, standaloneAttractionEvents));
    }

    public static string? ResolveParentParkId(HistorySitemapResolvedData resolvedData, HistoryEvent historyEvent)
    {
        if (!resolvedData.PublicItemById.TryGetValue(historyEvent.OwnerId, out ParkItem? item))
        {
            return null;
        }

        string? parkId = HistorySitemapCandidateResolver.NormalizeId(historyEvent.ContextParkId)
            ?? HistorySitemapCandidateResolver.NormalizeId(historyEvent.ParkId)
            ?? HistorySitemapCandidateResolver.NormalizeId(item.ParkId);

        return parkId is not null && resolvedData.PublicParkById.ContainsKey(parkId) ? parkId : null;
    }

    private static Dictionary<string, IReadOnlyCollection<string>> ResolveIndexableLanguagesByOwner(
        IReadOnlyCollection<string> languages,
        Dictionary<string, List<HistoryEvent>> eventsByOwnerId)
    {
        Dictionary<string, IReadOnlyCollection<string>> languagesById = new Dictionary<string, IReadOnlyCollection<string>>(StringComparer.OrdinalIgnoreCase);
        foreach (KeyValuePair<string, List<HistoryEvent>> ownerEvents in eventsByOwnerId)
        {
            IReadOnlyCollection<string> indexableLanguages = ResolveIndexableLanguages(languages, ownerEvents.Value);
            if (indexableLanguages.Count > 0)
            {
                languagesById[ownerEvents.Key] = indexableLanguages;
            }
        }

        return languagesById;
    }

    private static IReadOnlyCollection<string> ResolveIndexableLanguages(IReadOnlyCollection<string> languages, IReadOnlyCollection<HistoryEvent> events)
    {
        IReadOnlyDictionary<string, int> summaryLengths = SeoPageValuePolicy.MeasureHistoryTimelineSummaryLengths(events);
        return languages
            .Where(language => SeoPageValuePolicy.IsHistoryTimelineIndexable(
                events.Count,
                summaryLengths.GetValueOrDefault(language, 0)))
            .ToList();
    }

    private static void AddEvent(Dictionary<string, List<HistoryEvent>> eventsByOwnerId, string ownerId, HistoryEvent historyEvent)
    {
        if (!eventsByOwnerId.TryGetValue(ownerId, out List<HistoryEvent>? ownerEvents))
        {
            ownerEvents = new List<HistoryEvent>();
            eventsByOwnerId[ownerId] = ownerEvents;
        }

        ownerEvents.Add(historyEvent);
    }
}
