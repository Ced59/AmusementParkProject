using AmusementPark.Application.Features.Images.Ports;
using AmusementPark.Application.Features.News.Results;
using AmusementPark.Application.Features.ParkItems.Ports;
using AmusementPark.Application.Features.Parks.Ports;
using AmusementPark.Core.Domain.Images;
using AmusementPark.Core.Domain.News;
using AmusementPark.Core.Domain.Parks;

namespace AmusementPark.Application.Features.News.Services;

/// <summary>
/// Résout les liaisons optionnelles d'articles d'actualité (image
/// principale, parcs et éléments liés) en un nombre borné d'appels.
/// </summary>
public sealed class NewsArticleHydration
{
    private readonly IParkRepository parkRepository;
    private readonly IParkItemRepository parkItemRepository;
    private readonly IImageRepository imageRepository;

    public NewsArticleHydration(IParkRepository parkRepository, IParkItemRepository parkItemRepository, IImageRepository imageRepository)
    {
        this.parkRepository = parkRepository;
        this.parkItemRepository = parkItemRepository;
        this.imageRepository = imageRepository;
    }

    public async Task<IReadOnlyCollection<NewsArticleResult>> HydrateAsync(IReadOnlyCollection<NewsArticle> articles, CancellationToken cancellationToken)
    {
        List<string> parkIds = articles.SelectMany(article => article.LinkedParkIds).Distinct(StringComparer.OrdinalIgnoreCase).ToList();
        List<string> parkItemIds = articles.SelectMany(article => article.LinkedParkItemIds).Distinct(StringComparer.OrdinalIgnoreCase).ToList();
        List<string> imageIds = articles.Where(article => !string.IsNullOrWhiteSpace(article.HeroImageId)).Select(article => article.HeroImageId!).Distinct(StringComparer.OrdinalIgnoreCase).ToList();

        IReadOnlyCollection<Park> parks = parkIds.Count == 0
            ? Array.Empty<Park>()
            : await this.parkRepository.GetByIdsAsync(parkIds, cancellationToken);
        IReadOnlyCollection<ParkItem> parkItems = parkItemIds.Count == 0
            ? Array.Empty<ParkItem>()
            : await this.parkItemRepository.GetByIdsAsync(parkItemIds, cancellationToken);
        IReadOnlyCollection<Image> images = imageIds.Count == 0
            ? Array.Empty<Image>()
            : await this.imageRepository.GetByIdsAsync(imageIds, cancellationToken);

        Dictionary<string, Park> parksById = parks.ToDictionary(park => park.Id, StringComparer.OrdinalIgnoreCase);
        Dictionary<string, ParkItem> parkItemsById = parkItems.ToDictionary(item => item.Id, StringComparer.OrdinalIgnoreCase);
        Dictionary<string, Image> imagesById = images.ToDictionary(image => image.Id, StringComparer.OrdinalIgnoreCase);

        List<NewsArticleResult> results = new List<NewsArticleResult>();
        foreach (NewsArticle article in articles)
        {
            Image? heroImage = null;
            if (!string.IsNullOrWhiteSpace(article.HeroImageId))
            {
                imagesById.TryGetValue(article.HeroImageId, out heroImage);
            }

            results.Add(new NewsArticleResult
            {
                Article = article,
                HeroImage = heroImage,
                LinkedParks = article.LinkedParkIds.Where(id => parksById.ContainsKey(id)).Select(id => parksById[id]).ToList(),
                LinkedParkItems = article.LinkedParkItemIds.Where(id => parkItemsById.ContainsKey(id)).Select(id => parkItemsById[id]).ToList(),
            });
        }

        return results;
    }
}
