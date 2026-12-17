using AmusementPark.Application.Features.Images.Ports;
using AmusementPark.Application.Features.ParkItems.Ports;
using AmusementPark.Application.Common.Requests;
using AmusementPark.Application.Features.Parks.Results;
using AmusementPark.Core.Domain.Images;
using AmusementPark.Core.Domain.Parks;

namespace AmusementPark.Application.Features.Parks.Handlers;

internal static class HomeParkCardResultBuilder
{
    public static async Task<IReadOnlyCollection<HomeFeaturedParkResult>> BuildAsync(
        IReadOnlyCollection<Park> parks,
        IParkItemRepository parkItemRepository,
        CancellationToken cancellationToken,
        IImageRepository? imageRepository = null)
    {
        List<string> parkIds = parks
            .Where(static park => !string.IsNullOrWhiteSpace(park.Id))
            .Select(static park => park.Id.Trim())
            .Distinct(StringComparer.Ordinal)
            .ToList();

        IReadOnlyDictionary<string, IReadOnlyDictionary<ParkItemCategory, int>> countsByParkId =
            await parkItemRepository.GetCountsByCategoryForParkIdsAsync(
                parkIds,
                includeHidden: false,
                ClosedEntityFilter.OpenOnly,
                cancellationToken);

        // Photo représentative publiée : image principale si définie, sinon première
        // photo publiée de catégorie Park (jamais le logo, catégorie distincte).
        IReadOnlyDictionary<string, string> photoIdsByParkId = imageRepository is not null && parkIds.Count > 0
            ? await imageRepository.GetMainImageIdsByOwnersAsync(
                ImageOwnerType.Park,
                parkIds,
                ImageCategory.Park,
                publishedOnly: true,
                cancellationToken)
            : new Dictionary<string, string>(StringComparer.Ordinal);

        List<HomeFeaturedParkResult> results = new List<HomeFeaturedParkResult>(parks.Count);

        foreach (Park park in parks)
        {
            IReadOnlyDictionary<ParkItemCategory, int> countsByCategory =
                !string.IsNullOrWhiteSpace(park.Id)
                && countsByParkId.TryGetValue(park.Id, out IReadOnlyDictionary<ParkItemCategory, int>? counts)
                    ? counts
                    : new Dictionary<ParkItemCategory, int>();

            string? photoImageId = !string.IsNullOrWhiteSpace(park.Id)
                && photoIdsByParkId.TryGetValue(park.Id, out string? resolvedPhotoId)
                    ? resolvedPhotoId
                    : null;

            results.Add(new HomeFeaturedParkResult(
                park,
                countsByCategory,
                park.IsFeaturedOnHome,
                photoImageId));
        }

        return results;
    }
}
