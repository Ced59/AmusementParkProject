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

namespace AmusementPark.Application.Features.Seo.Services;

public sealed class ParkItemsSitemapSectionProvider : ISitemapSectionProvider
{
    private readonly IParkRepository parkRepository;
    private readonly IParkItemRepository parkItemRepository;
    private readonly IImageRepository imageRepository;

    public ParkItemsSitemapSectionProvider(IParkRepository parkRepository, IParkItemRepository parkItemRepository, IImageRepository imageRepository)
    {
        this.parkRepository = parkRepository;
        this.parkItemRepository = parkItemRepository;
        this.imageRepository = imageRepository;
    }

    public string Key => SitemapSectionKeys.ParkItems;

    public string FileName => "park-items.xml";

    public string DisplayName => "Éléments de parc";

    public async Task<IReadOnlyCollection<SitemapUrlEntry>> GetUrlsAsync(SitemapGenerationContext context, CancellationToken cancellationToken)
    {
        ArgumentNullException.ThrowIfNull(context);

        IReadOnlyCollection<string> languages = ParksSitemapSectionProvider.NormalizeLanguages(context.SupportedLanguages);
        IReadOnlyCollection<ParkItem> publicItems = await ParkItemListsSitemapSectionProvider.LoadPublicItemsAsync(this.parkItemRepository, cancellationToken);
        IReadOnlyDictionary<string, List<ParkItem>> publicItemsByParkId = ParkItemListsSitemapSectionProvider.GroupItemsByParkId(publicItems);

        IReadOnlyCollection<string> parentParkIds = publicItemsByParkId.Keys.ToList();

        IReadOnlyCollection<Park> parentParks = await this.parkRepository.GetByIdsAsync(parentParkIds, cancellationToken);
        Dictionary<string, Park> visibleParkById = parentParks
            .Where(static park => ParksSitemapSectionProvider.IsPublicPark(park))
            .ToDictionary(static park => park.Id!, static park => park, StringComparer.OrdinalIgnoreCase);
        Dictionary<string, string> parkSlugById = visibleParkById.ToDictionary(
            static pair => pair.Key,
            static pair => SeoSlugService.ToSlug(pair.Value.Name, "park"),
            StringComparer.OrdinalIgnoreCase);
        IReadOnlyDictionary<string, PublishedImageOwnerSummary> itemImageSummaries = await ParksSitemapSectionProvider.LoadPublishedImageOwnerSummariesAsync(
            this.imageRepository,
            ImageOwnerType.ParkItem,
            ImageCategory.ParkItem,
            cancellationToken);
        IReadOnlyDictionary<string, List<Image>> itemImagesByItemId = await ParksSitemapSectionProvider.LoadPublishedImagesByOwnerAsync(
            this.imageRepository,
            ImageOwnerType.ParkItem,
            new[] { ImageCategory.ParkItem },
            cancellationToken);

        List<SitemapUrlEntry> urls = new List<SitemapUrlEntry>();
        foreach (ParkItem item in publicItems)
        {
            if (!visibleParkById.TryGetValue(item.ParkId, out Park? parentPark))
            {
                continue;
            }

            bool isPublishable = item.EvaluateContentQuality().IsPublishable;
            bool hasPhoto = itemImageSummaries.TryGetValue(item.Id!, out PublishedImageOwnerSummary? imageSummary)
                && imageSummary.Count > 0;
            IReadOnlyCollection<Image> itemImages = itemImagesByItemId.GetValueOrDefault(item.Id!) ?? new List<Image>();
            bool hasTechnicalCharacteristics = SeoPageValuePolicy.HasParkItemTechnicalCharacteristics(item.AttractionDetails);
            IReadOnlyDictionary<string, int> descriptionLengthByLanguage = SeoPageValuePolicy.MeasureParkItemDescriptionLengths(item.Descriptions);

            string parkSlug = parkSlugById[item.ParkId];
            string itemSlug = SeoSlugService.ToSlug(item.Name, "item");
            foreach (string language in languages)
            {
                int descriptionLength = descriptionLengthByLanguage.GetValueOrDefault(language, 0);
                if (!SeoPageValuePolicy.IsParkItemIndexable(
                        item.Category,
                        isPublishable,
                        hasPhoto,
                        hasTechnicalCharacteristics,
                        descriptionLength,
                        item.AttractionDetails?.Status,
                        item.AdminReviewStatus))
                {
                    continue;
                }

                urls.Add(new SitemapUrlEntry($"/{language}/park/{parentPark.Id}/{parkSlug}/item/{item.Id}/{itemSlug}", item.UpdatedAtUtc, "weekly", 0.7m)
                {
                    Images = SitemapImageEntryBuilder.Build(itemImages, language),
                });
            }
        }

        return urls;
    }

    internal static bool IsPublicItem(ParkItem item)
    {
        return !string.IsNullOrWhiteSpace(item.Id) &&
               !string.IsNullOrWhiteSpace(item.ParkId) &&
               !string.IsNullOrWhiteSpace(item.Name) &&
               item.IsVisible &&
               !ParkItemStatusNormalizer.IsClosedDefinitively(item.AttractionDetails?.Status) &&
               item.AdminReviewStatus != AdminReviewStatus.NotRelevant;
    }
}
