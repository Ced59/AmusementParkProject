using AmusementPark.Application.Abstractions;
using AmusementPark.Application.Errors;
using AmusementPark.Application.Features.Images.Ports;
using AmusementPark.Application.Features.Parks.Ports;
using AmusementPark.Application.Features.Parks.Queries;
using AmusementPark.Application.Features.Parks.Results;
using AmusementPark.Core.Domain.Images;
using AmusementPark.Core.Domain.Parks;

namespace AmusementPark.Application.Features.Parks.Handlers;

/// <summary>
/// Handler de récupération d'une sélection aléatoire de parcs publics pour la home.
/// Chaque parc est enrichi de sa photo représentative publiée (catégorie Park,
/// jamais le logo), résolue en un seul lot comme pour les parcs mis en avant.
/// </summary>
public sealed class GetRandomVisibleParksQueryHandler : IQueryHandler<GetRandomVisibleParksQuery, ApplicationResult<IReadOnlyCollection<ParkListResult>>>
{
    private const int DefaultLimit = 4;
    private const int MinimumLimit = 1;
    private const int MaximumLimit = 4;

    private readonly IParkRepository parkRepository;
    private readonly IImageRepository? imageRepository;

    public GetRandomVisibleParksQueryHandler(IParkRepository parkRepository, IImageRepository? imageRepository = null)
    {
        this.parkRepository = parkRepository;
        this.imageRepository = imageRepository;
    }

    public async Task<ApplicationResult<IReadOnlyCollection<ParkListResult>>> HandleAsync(GetRandomVisibleParksQuery query, CancellationToken cancellationToken = default)
    {
        int requestedLimit = query.Limit <= 0 ? DefaultLimit : query.Limit;
        int normalizedLimit = Math.Clamp(requestedLimit, MinimumLimit, MaximumLimit);

        IReadOnlyCollection<Park> parks = await this.parkRepository.GetRandomVisibleAsync(normalizedLimit, query.ClosedFilter, cancellationToken);

        List<string> parkIds = parks
            .Where(static park => !string.IsNullOrWhiteSpace(park.Id))
            .Select(static park => park.Id.Trim())
            .Distinct(StringComparer.Ordinal)
            .ToList();

        IReadOnlyDictionary<string, string> photoIdsByParkId = this.imageRepository is not null && parkIds.Count > 0
            ? await this.imageRepository.GetMainImageIdsByOwnersAsync(
                ImageOwnerType.Park,
                parkIds,
                ImageCategory.Park,
                publishedOnly: true,
                cancellationToken)
            : new Dictionary<string, string>(StringComparer.Ordinal);

        List<ParkListResult> results = new List<ParkListResult>(parks.Count);

        foreach (Park park in parks)
        {
            string? photoImageId = !string.IsNullOrWhiteSpace(park.Id)
                && photoIdsByParkId.TryGetValue(park.Id, out string? resolvedPhotoId)
                    ? resolvedPhotoId
                    : null;

            results.Add(new ParkListResult
            {
                Park = park,
                PhotoImageId = photoImageId,
            });
        }

        return ApplicationResult<IReadOnlyCollection<ParkListResult>>.Success(results);
    }
}
