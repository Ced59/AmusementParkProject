using AmusementPark.Application.Abstractions;
using AmusementPark.Application.Common.Results;
using AmusementPark.Application.Errors;
using AmusementPark.Application.Features.History.Ports;
using AmusementPark.Application.Features.History.Queries;
using AmusementPark.Application.Features.History.Results;
using AmusementPark.Application.Features.Images.Ports;
using AmusementPark.Application.Features.Seo.Services;
using AmusementPark.Core.Domain.History;
using AmusementPark.Core.Domain.Images;
using AmusementPark.Core.Domain.Parks;

namespace AmusementPark.Application.Features.History.Handlers;

public sealed class GetPublicParkHistoricalTimelineQueryHandler :
    IQueryHandler<GetPublicParkHistoricalTimelineQuery, ApplicationResult<PublicParkHistoricalTimelineResult>>
{
    private const int MaximumLineageRelations = 200;
    private const int MaximumLineageSubjectsPerBatch = 20;

    private readonly PublicParkHistoricalDataLoader dataLoader;
    private readonly IHistoricalSourceRepository historicalSourceRepository;
    private readonly IHistoryEventRepository historyEventRepository;
    private readonly IHistoricalRelationRepository? historicalRelationRepository;
    private readonly IHistoricalSubjectPublicationStateReader? subjectPublicationStateReader;
    private readonly IImageRepository? imageRepository;

    public GetPublicParkHistoricalTimelineQueryHandler(
        PublicParkHistoricalDataLoader dataLoader,
        IHistoricalSourceRepository historicalSourceRepository,
        IHistoryEventRepository historyEventRepository,
        IHistoricalRelationRepository? historicalRelationRepository = null,
        IHistoricalSubjectPublicationStateReader? subjectPublicationStateReader = null,
        IImageRepository? imageRepository = null)
    {
        this.dataLoader = dataLoader;
        this.historicalSourceRepository = historicalSourceRepository;
        this.historyEventRepository = historyEventRepository;
        this.historicalRelationRepository = historicalRelationRepository;
        this.subjectPublicationStateReader = subjectPublicationStateReader;
        this.imageRepository = imageRepository;
    }

    public async Task<ApplicationResult<PublicParkHistoricalTimelineResult>> HandleAsync(
        GetPublicParkHistoricalTimelineQuery query,
        CancellationToken cancellationToken = default)
    {
        if (string.IsNullOrWhiteSpace(query.ParkId))
        {
            return ApplicationResult<PublicParkHistoricalTimelineResult>.Failure(
                ApplicationErrors.Required("parkId"));
        }

        if (query.Page < 1
            || query.PageSize < 1
            || query.PageSize > GetPublicParkHistoricalTimelineQuery.MaximumPageSize)
        {
            return ApplicationResult<PublicParkHistoricalTimelineResult>.Failure(
                ApplicationErrors.InvalidPagination());
        }

        string parkId = query.ParkId.Trim();
        PublicParkHistoricalData? data = await this.dataLoader.LoadAsync(parkId, cancellationToken);
        if (data?.RolloutGate?.HasPublicTimeline != true)
        {
            return ApplicationResult<PublicParkHistoricalTimelineResult>.Failure(
                ApplicationErrors.EntityNotFound(nameof(Park), parkId));
        }

        HistoricalParkRolloutGate rolloutGate = data.RolloutGate;
        PagedResult<HistoricalFact> factPage = this.dataLoader.CreateTimelinePage(
            data,
            query.Page,
            query.PageSize);
        HistoricalFact[] pageFacts = factPage.Items.ToArray();
        HistoricalSourceRevisionReference[] sourceReferences = pageFacts
            .SelectMany(static fact => fact.SourceReferences)
            .Distinct()
            .ToArray();
        IReadOnlyCollection<HistoricalSourceReference> loadedSources = sourceReferences.Length == 0
            ? Array.Empty<HistoricalSourceReference>()
            : await this.historicalSourceRepository.GetRevisionsAsync(
                sourceReferences,
                cancellationToken);
        IReadOnlyCollection<HistoricalSourceReference> latestTimelineSources = loadedSources.Count == 0
            ? Array.Empty<HistoricalSourceReference>()
            : await this.historicalSourceRepository.GetLatestRevisionsAsync(
                loadedSources.Select(static source => source.Id).Distinct().ToArray(),
                cancellationToken);
        Dictionary<(Guid Id, int Revision), HistoricalSourceReference> publicSources =
            HistoricalFactEvidenceValidator.FilterPublicTimelineSources(
                loadedSources,
                latestTimelineSources)
            .ToDictionary(static source => (source.Id, source.Revision));
        string[] narrativeIds = pageFacts
            .Select(static fact => fact.NarrativeContentId)
            .Where(static narrativeId => !string.IsNullOrWhiteSpace(narrativeId))
            .Select(static narrativeId => narrativeId!)
            .Distinct(StringComparer.Ordinal)
            .ToArray();
        IReadOnlyCollection<HistoryEvent> loadedNarratives = narrativeIds.Length == 0
            ? Array.Empty<HistoryEvent>()
            : await this.historyEventRepository.GetPublishedArticlesByIdsAsync(
                narrativeIds,
                cancellationToken);
        Dictionary<string, HistoryEvent> publicNarratives = loadedNarratives.ToDictionary(
            static narrative => narrative.Id,
            StringComparer.Ordinal);
        Dictionary<(HistoricalSubjectType Type, string Id), HistoricalSubject> publicCurrentSubjects =
            data.Subjects
                .Where(static subject => subject.PublicationPolicy
                    == HistoricalSubjectPublicationPolicy.FollowCurrentSubject)
                .ToDictionary(static subject => (subject.Type, subject.Id));
        HashSet<HistoricalSubjectKey> subjectsWithLineage = rolloutGate.HasPublicTimeline
            ? await this.LoadSubjectsWithLineageAsync(pageFacts, cancellationToken)
            : new HashSet<HistoricalSubjectKey>();
        HistoryEvent?[] pageNarratives = pageFacts
            .Select(fact => ResolvePublicNarrative(fact, publicNarratives, publicCurrentSubjects))
            .ToArray();
        string? mainImageId = null;
        IReadOnlyDictionary<string, string> parkItemMainImageIds =
            new Dictionary<string, string>();
        if (this.imageRepository is not null)
        {
            IReadOnlyDictionary<string, string> parkMainImageIds =
                await this.imageRepository.GetMainImageIdsByOwnersAsync(
                    ImageOwnerType.Park,
                    new[] { data.Park.Id },
                    ImageCategory.Park,
                    publishedOnly: true,
                    cancellationToken);
            mainImageId = parkMainImageIds.GetValueOrDefault(data.Park.Id);
            string[] parkItemSubjectIds = pageFacts
                .Select((fact, index) => (Fact: fact, Narrative: pageNarratives[index]))
                .Where(pair => pair.Fact.Subject.Type == HistoricalSubjectType.ParkItem
                    && string.IsNullOrWhiteSpace(pair.Narrative?.Article?.MainImageId)
                    && string.IsNullOrWhiteSpace(pair.Narrative?.MainImageId)
                    && publicCurrentSubjects.ContainsKey(
                        (pair.Fact.Subject.Type, pair.Fact.Subject.Id)))
                .Select(static pair => pair.Fact.Subject.Id)
                .Distinct(StringComparer.Ordinal)
                .ToArray();
            if (parkItemSubjectIds.Length > 0)
            {
                parkItemMainImageIds = await this.imageRepository.GetMainImageIdsByOwnersAsync(
                    ImageOwnerType.ParkItem,
                    parkItemSubjectIds,
                    ImageCategory.ParkItem,
                    publishedOnly: true,
                    cancellationToken);
            }
        }

        PublicHistoricalTimelineEntryResult[] entries = pageFacts
            .Select((fact, index) => new PublicHistoricalTimelineEntryResult(
                fact,
                fact.SourceReferences
                    .Select(reference => publicSources.GetValueOrDefault(
                        (reference.SourceId, reference.Revision)))
                    .Where(static source => source is not null)
                    .Select(static source => source!)
                    .ToArray(),
                pageNarratives[index],
                ResolveCurrentSubjectName(fact, publicCurrentSubjects),
                subjectsWithLineage.Contains(new HistoricalSubjectKey(
                    fact.Subject.Type,
                    fact.Subject.Id,
                    fact.Subject.ContextParkId)))
            {
                MainImageId = ResolveEntryMainImageId(
                    fact,
                    pageNarratives[index],
                    mainImageId,
                    parkItemMainImageIds),
            })
            .ToArray();
        PagedResult<PublicHistoricalTimelineEntryResult> page = new(
            entries,
            query.Page,
            query.PageSize,
            factPage.TotalItems);


        // La route publique de la frise historique est servie par ce handler :
        // il expose donc les memes signaux d'eligibilite SEO que la route
        // historique classique (longueurs cumulees des resumes par langue,
        // mesurees avec l'outil partage sur la projection publique du parc,
        // elements du parc inclus), faute de quoi le front laisserait la page
        // indexable la ou le sitemap l'exclut.
        IReadOnlyCollection<HistoryEvent> parkTimelineEvents = await this.historyEventRepository.GetParkTimelineSummaryAsync(
            parkId,
            false,
            true,
            Array.Empty<string>(),
            cancellationToken);
        IReadOnlyDictionary<string, int> summaryLengthsByLanguage =
            SeoPageValuePolicy.MeasureHistoryTimelineSummaryLengths(parkTimelineEvents);
        return ApplicationResult<PublicParkHistoricalTimelineResult>.Success(
            new PublicParkHistoricalTimelineResult(
                data.Park,
                page,
                data.ZoneNames,
                rolloutGate.IsOpen,
                summaryLengthsByLanguage)
            {
                MainImageId = mainImageId
            });
    }

    private async Task<HashSet<HistoricalSubjectKey>> LoadSubjectsWithLineageAsync(
        IReadOnlyCollection<HistoricalFact> facts,
        CancellationToken cancellationToken)
    {
        if (this.historicalRelationRepository is null
            || this.subjectPublicationStateReader is null
            || facts.Count == 0)
        {
            return new HashSet<HistoricalSubjectKey>();
        }

        HistoricalSubjectKey[] keys = facts
            .Select(static fact => new HistoricalSubjectKey(
                fact.Subject.Type,
                fact.Subject.Id,
                fact.Subject.ContextParkId))
            .Distinct()
            .ToArray();
        Dictionary<Guid, HistoricalRelation> relationsById = new();
        foreach (HistoricalSubjectKey[] keyBatch in keys.Chunk(MaximumLineageSubjectsPerBatch))
        {
            IReadOnlyCollection<HistoricalRelation> batchRelations =
                await this.historicalRelationRepository
                    .GetLatestDecisionEligibleRevisionsTouchingEachSubjectAsync(
                        keyBatch,
                        MaximumLineageRelations,
                        cancellationToken);
            foreach (HistoricalRelation relation in batchRelations)
            {
                relationsById[relation.Id] = relation;
            }
        }

        HistoricalRelation[] relations = relationsById.Values.ToArray();
        HistoricalSubject[] relationSubjects = relations
            .SelectMany(static relation => new[] { relation.Source, relation.Target })
            .DistinctBy(static subject => (subject.Type, subject.Id, subject.ContextParkId))
            .ToArray();
        IReadOnlySet<HistoricalSubjectKey> publicCurrentKeys =
            await this.subjectPublicationStateReader.GetPublicSubjectKeysAsync(
                relationSubjects,
                cancellationToken);
        HistoricalRelationSourceRevisionReference[] references = relations
            .SelectMany(static relation => relation.SourceReferences)
            .DistinctBy(static reference => (reference.SourceId, reference.Revision))
            .ToArray();
        IReadOnlyCollection<HistoricalSourceReference> sources = references.Length == 0
            ? Array.Empty<HistoricalSourceReference>()
            : await this.historicalSourceRepository.GetRevisionsAsync(references, cancellationToken);
        IReadOnlyCollection<HistoricalSourceReference> latestSources = sources.Count == 0
            ? Array.Empty<HistoricalSourceReference>()
            : await this.historicalSourceRepository.GetLatestRevisionsAsync(
                sources.Select(static source => source.Id).Distinct().ToArray(),
                cancellationToken);
        IReadOnlyCollection<HistoricalSourceReference> currentlyPublicSources =
            HistoricalRelationEvidenceValidator.FilterCurrentlyAdmissiblePublicSources(
                sources,
                latestSources);
        return relations
            .Where(relation => IsPublic(relation.Source, publicCurrentKeys)
                && IsPublic(relation.Target, publicCurrentKeys)
                && HistoricalRelationEvidenceValidator.HasAdmissiblePublicSupport(
                    relation,
                    currentlyPublicSources))
            .SelectMany(static relation => new[]
            {
                new HistoricalSubjectKey(
                    relation.Source.Type,
                    relation.Source.Id,
                    relation.Source.ContextParkId),
                new HistoricalSubjectKey(
                    relation.Target.Type,
                    relation.Target.Id,
                    relation.Target.ContextParkId),
            })
            .Where(keys.Contains)
            .ToHashSet();
    }

    private static bool IsPublic(
        HistoricalSubject subject,
        IReadOnlySet<HistoricalSubjectKey> publicCurrentKeys)
    {
        return subject.PublicationPolicy switch
        {
            HistoricalSubjectPublicationPolicy.FollowCurrentSubject => publicCurrentKeys.Contains(
                new HistoricalSubjectKey(subject.Type, subject.Id, subject.ContextParkId)),
            HistoricalSubjectPublicationPolicy.HistoricalOnly => subject.Type is not HistoricalSubjectType.ParkItem
                    and not HistoricalSubjectType.ParkZone
                || publicCurrentKeys.Contains(new HistoricalSubjectKey(
                    subject.Type,
                    subject.Id,
                    subject.ContextParkId)),
            _ => false,
        };
    }

    private static HistoryEvent? ResolvePublicNarrative(
        HistoricalFact fact,
        IReadOnlyDictionary<string, HistoryEvent> narratives,
        IReadOnlyDictionary<(HistoricalSubjectType Type, string Id), HistoricalSubject> publicCurrentSubjects)
    {
        if (fact.NarrativeContentId is null
            || !narratives.TryGetValue(fact.NarrativeContentId, out HistoryEvent? narrative)
            || !publicCurrentSubjects.ContainsKey((fact.Subject.Type, fact.Subject.Id)))
        {
            return null;
        }

        HistoryEntityType? expectedEntityType = fact.Subject.Type switch
        {
            HistoricalSubjectType.Park => HistoryEntityType.Park,
            HistoricalSubjectType.ParkItem => HistoryEntityType.ParkItem,
            _ => null,
        };
        return expectedEntityType == narrative.EntityType
            && string.Equals(narrative.OwnerId, fact.Subject.Id, StringComparison.Ordinal)
                ? narrative
                : null;
    }

    // Photo d'une entrée de la frise, restaurée après la refonte « explorer »
    // qui avait reconstruit la frise parc sur le modèle par faits sans
    // reporter la photo que la frise classique affiche par événement.
    // Priorité identique à la frise classique et à la frise des attractions
    // autonomes : image de l'article publié du récit, puis image propre à
    // l'événement, puis photo principale publiée du sujet. Les éléments
    // sans sujet courant public ne sont jamais interrogés (leurs
    // identifiants ne sont pas collectés), donc aucune photo de
    // substitution ne peut apparaître pour eux.
    private static string? ResolveEntryMainImageId(
        HistoricalFact fact,
        HistoryEvent? narrative,
        string? parkMainImageId,
        IReadOnlyDictionary<string, string> parkItemMainImageIds)
    {
        string? narrativeImageId = narrative?.Article?.MainImageId ?? narrative?.MainImageId;
        if (!string.IsNullOrWhiteSpace(narrativeImageId))
        {
            return narrativeImageId;
        }

        return fact.Subject.Type switch
        {
            HistoricalSubjectType.ParkItem => parkItemMainImageIds.GetValueOrDefault(fact.Subject.Id),
            HistoricalSubjectType.Park => parkMainImageId,
            _ => null,
        };
    }

    private static string? ResolveCurrentSubjectName(
        HistoricalFact fact,
        IReadOnlyDictionary<(HistoricalSubjectType Type, string Id), HistoricalSubject> publicCurrentSubjects)
    {
        return fact.Subject.Type == HistoricalSubjectType.ParkItem
            && publicCurrentSubjects.TryGetValue(
                (fact.Subject.Type, fact.Subject.Id),
                out HistoricalSubject? currentSubject)
                    ? currentSubject.HistoricalLabel
                    : null;
    }
}
