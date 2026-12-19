using AmusementPark.Application.Common.Results;
using AmusementPark.Application.Features.Images.Contracts;
using AmusementPark.Application.Features.Images.Ports;
using AmusementPark.Application.Features.AttractionManufacturers.Ports;
using AmusementPark.Application.Features.ParkFounders.Ports;
using AmusementPark.Application.Features.ParkItems.Ports;
using AmusementPark.Application.Features.ParkOperators.Ports;
using AmusementPark.Application.Features.Parks.Ports;
using AmusementPark.Application.Features.ParkZones.Ports;
using AmusementPark.Application.Features.Seo.Models;
using AmusementPark.Application.Features.Seo.Ports;
using AmusementPark.Application.Features.TechnicalPages.Ports;
using AmusementPark.Core.Domain.Images;
using AmusementPark.Core.Domain.Parks;
using AmusementPark.Core.Domain.TechnicalPages;
using AmusementPark.Core.Localization;

namespace AmusementPark.Application.Features.Seo.Services;

/// <summary>
/// Provider des références publiques : exploitants, fondateurs et constructeurs.
/// Une référence n'entre au sitemap, par langue, que si elle est reliée à au
/// moins trois entités publiques (parcs pour exploitants et fondateurs,
/// attractions pour constructeurs) et porte une description réelle dans
/// cette langue (voir <see cref="SeoPageValuePolicy.IsReferenceIndexable"/>).
/// </summary>
public sealed class ReferencesSitemapSectionProvider : ISitemapSectionProvider
{
    private readonly IParkOperatorRepository parkOperatorRepository;
    private readonly IParkFounderRepository parkFounderRepository;
    private readonly IAttractionManufacturerRepository attractionManufacturerRepository;
    private readonly IParkRepository parkRepository;
    private readonly IParkItemRepository parkItemRepository;

    public ReferencesSitemapSectionProvider(
        IParkOperatorRepository parkOperatorRepository,
        IParkFounderRepository parkFounderRepository,
        IAttractionManufacturerRepository attractionManufacturerRepository,
        IParkRepository parkRepository,
        IParkItemRepository parkItemRepository)
    {
        this.parkOperatorRepository = parkOperatorRepository;
        this.parkFounderRepository = parkFounderRepository;
        this.attractionManufacturerRepository = attractionManufacturerRepository;
        this.parkRepository = parkRepository;
        this.parkItemRepository = parkItemRepository;
    }

    public string Key => SitemapSectionKeys.References;

    public string FileName => "references.xml";

    public string DisplayName => "Références";

    public async Task<IReadOnlyCollection<SitemapUrlEntry>> GetUrlsAsync(SitemapGenerationContext context, CancellationToken cancellationToken)
    {
        ArgumentNullException.ThrowIfNull(context);

        IReadOnlyCollection<string> languages = ParksSitemapSectionProvider.NormalizeLanguages(context.SupportedLanguages);
        List<SitemapUrlEntry> urls = new List<SitemapUrlEntry>();

        IReadOnlyCollection<Park> publicParks = await SitemapPublicCandidateLoader.LoadPublicParksAsync(this.parkRepository, cancellationToken);
        Dictionary<string, int> parkCountByOperatorId = CountParksByReferenceId(publicParks, static park => park.OperatorId);
        Dictionary<string, int> parkCountByFounderId = CountParksByReferenceId(publicParks, static park => park.FounderId);

        IReadOnlyCollection<ParkOperator> operators = await this.parkOperatorRepository.GetAllAsync(cancellationToken);
        foreach (ParkOperator entity in operators.Where(static entity => entity.AdminReviewStatus != AdminReviewStatus.NotRelevant))
        {
            int linkCount = entity.Id is not null ? parkCountByOperatorId.GetValueOrDefault(entity.Id) : 0;
            AddReferenceUrls(urls, languages, "park-operator", entity.Id, entity.Name, entity.UpdatedAtUtc, linkCount, entity.Description);
        }

        IReadOnlyCollection<ParkFounder> founders = await this.parkFounderRepository.GetAllAsync(cancellationToken);
        foreach (ParkFounder entity in founders)
        {
            int linkCount = entity.Id is not null ? parkCountByFounderId.GetValueOrDefault(entity.Id) : 0;
            AddReferenceUrls(urls, languages, "park-founder", entity.Id, entity.Name, entity.UpdatedAtUtc, linkCount, entity.Biography);
        }

        IReadOnlyCollection<AttractionManufacturer> manufacturers = await this.attractionManufacturerRepository.GetAllAsync(cancellationToken);
        List<AttractionManufacturer> visibleManufacturers = manufacturers
            .Where(static entity => entity.IsVisible && entity.AdminReviewStatus != AdminReviewStatus.NotRelevant)
            .ToList();
        IReadOnlyCollection<string> manufacturerIds = visibleManufacturers
            .Select(static entity => entity.Id)
            .Where(static id => !string.IsNullOrWhiteSpace(id))
            .Select(static id => id!)
            .ToList();
        IReadOnlyDictionary<string, int> attractionCounts = manufacturerIds.Count == 0
            ? new Dictionary<string, int>(StringComparer.OrdinalIgnoreCase)
            : await this.parkItemRepository.GetAttractionCountsByManufacturerIdsAsync(manufacturerIds, cancellationToken, includeHidden: false);
        foreach (AttractionManufacturer entity in visibleManufacturers)
        {
            int linkCount = entity.Id is not null ? attractionCounts.GetValueOrDefault(entity.Id) : 0;
            AddReferenceUrls(urls, languages, "park-manufacturer", entity.Id, entity.Name, entity.UpdatedAtUtc, linkCount, entity.Biography);
        }

        return urls;
    }

    private static Dictionary<string, int> CountParksByReferenceId(IReadOnlyCollection<Park> publicParks, Func<Park, string?> referenceIdSelector)
    {
        Dictionary<string, int> counts = new Dictionary<string, int>(StringComparer.OrdinalIgnoreCase);
        foreach (Park park in publicParks)
        {
            string? referenceId = referenceIdSelector(park);
            if (string.IsNullOrWhiteSpace(referenceId))
            {
                continue;
            }

            counts[referenceId] = counts.GetValueOrDefault(referenceId) + 1;
        }

        return counts;
    }

    private static void AddReferenceUrls(
        List<SitemapUrlEntry> urls,
        IReadOnlyCollection<string> languages,
        string routeSegment,
        string? id,
        string? name,
        DateTime? lastModifiedUtc,
        int linkCount,
        IEnumerable<LocalizedText>? descriptions)
    {
        if (string.IsNullOrWhiteSpace(id) || string.IsNullOrWhiteSpace(name))
        {
            return;
        }

        IReadOnlyDictionary<string, int> descriptionLengths = SeoPageValuePolicy.MeasureLocalizedDescriptionLengths(descriptions);
        string slug = SeoSlugService.ToSlug(name, "reference");
        foreach (string language in languages)
        {
            if (!SeoPageValuePolicy.IsReferenceIndexable(linkCount, descriptionLengths.GetValueOrDefault(language, 0)))
            {
                continue;
            }

            urls.Add(new SitemapUrlEntry($"/{language}/{routeSegment}/{id}/{slug}", lastModifiedUtc, "monthly", 0.55m));
        }
    }
}
