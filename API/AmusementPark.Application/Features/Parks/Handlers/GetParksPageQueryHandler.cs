using AmusementPark.Application.Abstractions;
using AmusementPark.Application.Common.Requests;
using AmusementPark.Application.Common.Results;
using AmusementPark.Application.Errors;
using AmusementPark.Application.Features.AttractionManufacturers.Ports;
using AmusementPark.Application.Features.History.Ports;
using AmusementPark.Application.Features.Images.Ports;
using AmusementPark.Application.Features.ParkItems.Contracts;
using AmusementPark.Application.Features.ParkItems.Ports;
using AmusementPark.Application.Features.ParkFounders.Ports;
using AmusementPark.Application.Features.ParkOpeningHours.Ports;
using AmusementPark.Application.Features.ParkOperators.Ports;
using AmusementPark.Application.Features.ParkPricing.Ports;
using AmusementPark.Application.Features.ParkZones.Ports;
using AmusementPark.Application.Features.Parks.Contracts;
using AmusementPark.Application.Features.Parks.Ports;
using AmusementPark.Application.Features.Parks.Queries;
using AmusementPark.Application.Features.Parks.Results;
using AmusementPark.Application.Features.Parks.Services;
using AmusementPark.Application.Validation;
using AmusementPark.Core.Domain.Images;
using AmusementPark.Core.Domain.Parks;
using ParkPricingEntity = AmusementPark.Core.Domain.Parks.ParkPricing;

namespace AmusementPark.Application.Features.Parks.Handlers;

/// <summary>
/// Handler de recuperation paginee des parcs.
/// </summary>
public sealed class GetParksPageQueryHandler : IQueryHandler<GetParksPageQuery, ApplicationResult<PagedResult<ParkListResult>>>
{
    private readonly IParkRepository parkRepository;
    private readonly IParkItemRepository parkItemRepository;
    private readonly IParkOpeningHoursRepository parkOpeningHoursRepository;
    private readonly ParkOpeningHoursAdminStatusResolver openingHoursStatusResolver;
    private readonly PagedQueryValidator pagedQueryValidator;
    private readonly IParkZoneRepository? parkZoneRepository;
    private readonly IImageRepository? imageRepository;
    private readonly IHistoryEventRepository? historyEventRepository;
    private readonly IParkPricingRepository? parkPricingRepository;
    private readonly IParkFounderRepository? parkFounderRepository;
    private readonly IParkOperatorRepository? parkOperatorRepository;
    private readonly IAttractionManufacturerRepository? attractionManufacturerRepository;

    public GetParksPageQueryHandler(
        IParkRepository parkRepository,
        IParkItemRepository parkItemRepository,
        IParkOpeningHoursRepository parkOpeningHoursRepository,
        ParkOpeningHoursAdminStatusResolver openingHoursStatusResolver,
        PagedQueryValidator pagedQueryValidator,
        IParkZoneRepository? parkZoneRepository = null,
        IImageRepository? imageRepository = null,
        IHistoryEventRepository? historyEventRepository = null,
        IParkPricingRepository? parkPricingRepository = null,
        IParkFounderRepository? parkFounderRepository = null,
        IParkOperatorRepository? parkOperatorRepository = null,
        IAttractionManufacturerRepository? attractionManufacturerRepository = null)
    {
        this.parkRepository = parkRepository;
        this.parkItemRepository = parkItemRepository;
        this.parkOpeningHoursRepository = parkOpeningHoursRepository;
        this.openingHoursStatusResolver = openingHoursStatusResolver;
        this.pagedQueryValidator = pagedQueryValidator;
        this.parkZoneRepository = parkZoneRepository;
        this.imageRepository = imageRepository;
        this.historyEventRepository = historyEventRepository;
        this.parkPricingRepository = parkPricingRepository;
        this.parkFounderRepository = parkFounderRepository;
        this.parkOperatorRepository = parkOperatorRepository;
        this.attractionManufacturerRepository = attractionManufacturerRepository;
    }

    public async Task<ApplicationResult<PagedResult<ParkListResult>>> HandleAsync(GetParksPageQuery query, CancellationToken cancellationToken = default)
    {
        IReadOnlyCollection<ApplicationError> errors = this.pagedQueryValidator.Validate(query.Paging);
        if (errors.Count > 0)
        {
            return ApplicationResult<PagedResult<ParkListResult>>.Failure(errors);
        }

        if (RequiresApplicationLevelPage(query.SortField, query.OpeningHoursFilter))
        {
            PagedResult<ParkListResult> sortedResult = await this.LoadApplicationLevelPageAsync(query, cancellationToken);
            return ApplicationResult<PagedResult<ParkListResult>>.Success(sortedResult);
        }

        PagedResult<Park> page = await this.LoadRepositoryPageAsync(
            query,
            query.Paging.Page,
            query.Paging.PageSize,
            query.SortField,
            query.SortDescending,
            cancellationToken);

        PagedResult<ParkListResult> result = await this.EnrichAsync(page, query.IncludeHidden, query.IncludeHidden, query.IncludeHidden, query.ClosedFilter, cancellationToken);
        return ApplicationResult<PagedResult<ParkListResult>>.Success(result);
    }

    private async Task<PagedResult<ParkListResult>> LoadApplicationLevelPageAsync(GetParksPageQuery query, CancellationToken cancellationToken)
    {
        PagedResult<Park> countProbe = await this.LoadRepositoryPageAsync(
            query,
            1,
            1,
            ParkAdminSortField.Default,
            false,
            cancellationToken);

        if (countProbe.TotalItems == 0)
        {
            return new PagedResult<ParkListResult>(new List<ParkListResult>(), query.Paging.Page, query.Paging.PageSize, 0);
        }

        ParkAdminSortField repositorySortField = RequiresApplicationLevelSort(query.SortField)
            ? ParkAdminSortField.Default
            : query.SortField;
        int allPageSize = checked((int)Math.Min(countProbe.TotalItems, int.MaxValue));
        PagedResult<Park> allParks = await this.LoadRepositoryPageAsync(
            query,
            1,
            allPageSize,
            repositorySortField,
            query.SortDescending,
            cancellationToken);
        PagedResult<ParkListResult> enrichedPage = await this.EnrichAsync(allParks, true, true, query.IncludeHidden, query.ClosedFilter, cancellationToken);
        List<ParkListResult> filteredItems = ApplyOpeningHoursFilter(enrichedPage.Items, query.OpeningHoursFilter);
        List<ParkListResult> sortedItems = RequiresApplicationLevelSort(query.SortField)
            ? SortApplicationLevel(filteredItems, query.SortField, query.SortDescending)
            : filteredItems;
        List<ParkListResult> pagedItems = sortedItems
            .Skip((query.Paging.Page - 1) * query.Paging.PageSize)
            .Take(query.Paging.PageSize)
            .ToList();

        return new PagedResult<ParkListResult>(pagedItems, query.Paging.Page, query.Paging.PageSize, filteredItems.Count);
    }

    private Task<PagedResult<Park>> LoadRepositoryPageAsync(
        GetParksPageQuery query,
        int page,
        int pageSize,
        ParkAdminSortField sortField,
        bool sortDescending,
        CancellationToken cancellationToken)
    {
        if (!query.Status.HasValue)
        {
            return this.parkRepository.GetPageAsync(
                page,
                pageSize,
                query.IncludeHidden,
                query.IsVisible,
                query.AdminReviewStatus,
                query.Type,
                query.CountryCode,
                query.HasValidCoordinates,
                query.ClosedFilter,
                cancellationToken,
                sortField,
                sortDescending,
                query.AudienceClassificationFilter);
        }

        ParkSearchCriteria criteria = ParkSearchCriteria.Empty with
        {
            AudienceClassificationFilter = query.AudienceClassificationFilter,
            Status = query.Status,
        };
        return this.parkRepository.SearchAsync(
            criteria,
            page,
            pageSize,
            query.IncludeHidden,
            query.IsVisible,
            query.AdminReviewStatus,
            query.Type,
            query.CountryCode,
            query.HasValidCoordinates,
            ClosedEntityFilter.All,
            cancellationToken,
            sortField,
            sortDescending);
    }

    private async Task<PagedResult<ParkListResult>> EnrichAsync(PagedResult<Park> page, bool includeCounts, bool includeOpeningHours, bool includeDataCompleteness, ClosedEntityFilter closedFilter, CancellationToken cancellationToken)
    {
        List<string> parkIds = page.Items
            .Select(static park => park.Id)
            .Where(static parkId => !string.IsNullOrWhiteSpace(parkId))
            .Select(static parkId => parkId!)
            .ToList();

        // Photo représentative publiée : image principale si définie, sinon première
        // photo publiée de catégorie Park (jamais le logo, catégorie distincte).
        IReadOnlyDictionary<string, string> photoIdsByParkId = this.imageRepository is not null && parkIds.Count > 0
            ? await this.imageRepository.GetMainImageIdsByOwnersAsync(
                ImageOwnerType.Park,
                parkIds,
                ImageCategory.Park,
                publishedOnly: true,
                cancellationToken)
            : new Dictionary<string, string>(StringComparer.Ordinal);

        bool loadCounts = includeCounts || includeDataCompleteness;
        bool loadOpeningHours = includeOpeningHours || includeDataCompleteness;
        IReadOnlyDictionary<string, ParkItemVisibilityCounts> counts = loadCounts
            ? await this.parkItemRepository.GetVisibilityCountsByParkIdsAsync(parkIds, cancellationToken)
            : new Dictionary<string, ParkItemVisibilityCounts>(StringComparer.Ordinal);
        // Compteurs par catégorie pour les cartes de liste : un seul appel groupé
        // pour toute la page (jamais un appel par parc), avec la même visibilité
        // que les compteurs globaux et le filtre de fermeture de la requête.
        IReadOnlyDictionary<string, IReadOnlyDictionary<ParkItemCategory, int>> countsByCategoryByParkId = parkIds.Count > 0
            ? await this.parkItemRepository.GetCountsByCategoryForParkIdsAsync(parkIds, includeCounts, closedFilter, cancellationToken)
                ?? new Dictionary<string, IReadOnlyDictionary<ParkItemCategory, int>>(StringComparer.Ordinal)
            : new Dictionary<string, IReadOnlyDictionary<ParkItemCategory, int>>(StringComparer.Ordinal);
        IReadOnlyDictionary<string, ParkOpeningHoursScheduleSummary> openingHoursSummaries = loadOpeningHours
            ? await this.parkOpeningHoursRepository.GetSummariesByParkIdsAsync(parkIds, cancellationToken)
            : new Dictionary<string, ParkOpeningHoursScheduleSummary>(StringComparer.Ordinal);
        IReadOnlyDictionary<string, ParkOpeningHoursSchedule> openingHoursSchedules = includeDataCompleteness
            ? (await this.parkOpeningHoursRepository.GetPublicTextByParkIdsAsync(parkIds, cancellationToken))
                .Where(static schedule => !string.IsNullOrWhiteSpace(schedule.ParkId))
                .GroupBy(static schedule => schedule.ParkId.Trim(), StringComparer.Ordinal)
                .ToDictionary(static group => group.Key, static group => group.First(), StringComparer.Ordinal)
            : new Dictionary<string, ParkOpeningHoursSchedule>(StringComparer.Ordinal);
        IReadOnlyDictionary<string, ParkPricingEntity> pricingByParkId = includeDataCompleteness && this.parkPricingRepository is not null
            ? (await this.parkPricingRepository.GetPublicTextByParkIdsAsync(parkIds, cancellationToken))
                .Where(static pricing => !string.IsNullOrWhiteSpace(pricing.ParkId))
                .GroupBy(static pricing => pricing.ParkId.Trim(), StringComparer.Ordinal)
                .ToDictionary(static group => group.Key, static group => group.First(), StringComparer.Ordinal)
            : new Dictionary<string, ParkPricingEntity>(StringComparer.Ordinal);
        IReadOnlyDictionary<string, ParkDataCompletenessContext> dataCompletenessContexts = includeDataCompleteness
            ? await DataCompletenessContextFactory.BuildParkContextsAsync(
                page.Items,
                counts,
                openingHoursSummaries,
                new ParkOpeningHoursAdminStatusResolverAccessor(summary => this.openingHoursStatusResolver.ResolveCoverage(summary).Status),
                this.parkItemRepository,
                this.parkZoneRepository,
                this.imageRepository,
                this.historyEventRepository,
                cancellationToken,
                openingHoursSchedulesByParkId: openingHoursSchedules,
                pricingByParkId: pricingByParkId,
                parkFounderRepository: this.parkFounderRepository,
                parkOperatorRepository: this.parkOperatorRepository,
                attractionManufacturerRepository: this.attractionManufacturerRepository)
            : new Dictionary<string, ParkDataCompletenessContext>(StringComparer.Ordinal);
        List<ParkListResult> items = page.Items
            .Select(park =>
            {
                ParkItemVisibilityCounts? itemCounts = !string.IsNullOrWhiteSpace(park.Id) && counts.TryGetValue(park.Id, out ParkItemVisibilityCounts? resolvedCounts)
                    ? resolvedCounts
                    : null;
                ParkOpeningHoursScheduleSummary? openingHoursSummary = !string.IsNullOrWhiteSpace(park.Id) && openingHoursSummaries.TryGetValue(park.Id, out ParkOpeningHoursScheduleSummary? resolvedSummary)
                    ? resolvedSummary
                    : null;
                ParkDataCompletenessContext? dataCompletenessContext = !string.IsNullOrWhiteSpace(park.Id) && dataCompletenessContexts.TryGetValue(park.Id, out ParkDataCompletenessContext? resolvedContext)
                    ? resolvedContext
                    : null;
                IReadOnlyDictionary<ParkItemCategory, int>? countsByCategory = !string.IsNullOrWhiteSpace(park.Id) && countsByCategoryByParkId.TryGetValue(park.Id, out IReadOnlyDictionary<ParkItemCategory, int>? resolvedCountsByCategory)
                    ? resolvedCountsByCategory
                    : null;

                string? photoImageId = !string.IsNullOrWhiteSpace(park.Id) && photoIdsByParkId.TryGetValue(park.Id, out string? resolvedPhotoId)
                    ? resolvedPhotoId
                    : null;

                return new ParkListResult
                {
                    Park = park,
                    PhotoImageId = photoImageId,
                    ParkItemsTotalCount = loadCounts ? itemCounts?.TotalCount ?? 0 : null,
                    ParkItemsVisibleCount = loadCounts ? itemCounts?.VisibleCount ?? 0 : null,
                    CountsByCategory = countsByCategory,
                    OpeningHours = includeOpeningHours ? this.ToOpeningHoursSummaryResult(openingHoursSummary) : null,
                    DataCompleteness = includeDataCompleteness ? park.CalculateDataCompletenessScore(dataCompletenessContext) : null,
                };
            })
            .ToList();

        return new PagedResult<ParkListResult>(items, page.Page, page.PageSize, page.TotalItems);
    }

    private ParkOpeningHoursAdminSummaryResult ToOpeningHoursSummaryResult(ParkOpeningHoursScheduleSummary? summary)
    {
        ParkOpeningHoursAdminCoverage coverage = this.openingHoursStatusResolver.ResolveCoverage(summary);
        return new ParkOpeningHoursAdminSummaryResult
        {
            HasOpeningHours = summary is not null && summary.HasScheduleData,
            Status = coverage.Status,
            TimeZoneId = summary?.TimeZoneId,
            FirstDate = summary?.FirstDate,
            LastDate = summary?.LastDate,
            CompleteUntilDate = coverage.CompleteUntilDate,
            CompleteForDays = coverage.CompleteForDays,
            WarningThresholdDays = coverage.WarningThresholdDays,
            LastVerifiedAtUtc = summary?.LastVerifiedAtUtc,
            UpdatedAtUtc = summary?.UpdatedAtUtc,
        };
    }

    private static bool RequiresApplicationLevelPage(ParkAdminSortField sortField, ParkOpeningHoursAdminFilter openingHoursFilter)
    {
        return RequiresApplicationLevelSort(sortField) || openingHoursFilter != ParkOpeningHoursAdminFilter.All;
    }

    private static bool RequiresApplicationLevelSort(ParkAdminSortField sortField)
    {
        return sortField == ParkAdminSortField.ParkItemsTotalCount
            || sortField == ParkAdminSortField.ParkItemsVisibleCount
            || sortField == ParkAdminSortField.OpeningHoursStatus
            || sortField == ParkAdminSortField.DataCompletenessScore;
    }

    private static List<ParkListResult> SortApplicationLevel(IReadOnlyCollection<ParkListResult> items, ParkAdminSortField sortField, bool sortDescending)
    {
        Func<ParkListResult, int> keySelector = sortField switch
        {
            ParkAdminSortField.ParkItemsVisibleCount => static item => item.ParkItemsVisibleCount ?? 0,
            ParkAdminSortField.OpeningHoursStatus => static item => (int)(item.OpeningHours?.Status ?? ParkOpeningHoursAdminStatus.NotConfigured),
            ParkAdminSortField.DataCompletenessScore => static item => item.DataCompleteness?.CompletenessScore ?? 0,
            _ => static item => item.ParkItemsTotalCount ?? 0,
        };

        IOrderedEnumerable<ParkListResult> orderedItems = sortDescending
            ? items.OrderByDescending(keySelector)
            : items.OrderBy(keySelector);

        return orderedItems
            .ThenBy(static item => item.Park.Name, StringComparer.OrdinalIgnoreCase)
            .ThenBy(static item => item.Park.Id, StringComparer.Ordinal)
            .ToList();
    }

    private static List<ParkListResult> ApplyOpeningHoursFilter(IReadOnlyCollection<ParkListResult> items, ParkOpeningHoursAdminFilter filter)
    {
        if (filter == ParkOpeningHoursAdminFilter.All)
        {
            return items.ToList();
        }

        return items
            .Where(item => MatchesOpeningHoursFilter(item.OpeningHours, filter))
            .ToList();
    }

    private static bool MatchesOpeningHoursFilter(ParkOpeningHoursAdminSummaryResult? summary, ParkOpeningHoursAdminFilter filter)
    {
        bool hasOpeningHours = summary?.HasOpeningHours == true;
        return filter switch
        {
            ParkOpeningHoursAdminFilter.Configured => hasOpeningHours,
            ParkOpeningHoursAdminFilter.NotConfigured => !hasOpeningHours,
            ParkOpeningHoursAdminFilter.UpToDate => summary?.Status == ParkOpeningHoursAdminStatus.UpToDate,
            ParkOpeningHoursAdminFilter.NeedsUpdate => summary?.Status == ParkOpeningHoursAdminStatus.NeedsUpdate,
            ParkOpeningHoursAdminFilter.Expired => summary?.Status == ParkOpeningHoursAdminStatus.Expired,
            _ => true,
        };
    }
}
