using AmusementPark.Application.Abstractions;
using AmusementPark.Application.Errors;
using AmusementPark.Application.Features.Images.Ports;
using AmusementPark.Application.Features.ParkItems.Ports;
using AmusementPark.Application.Features.Parks;
using AmusementPark.Application.Features.Parks.Ports;
using AmusementPark.Application.Features.ParkZones.Ports;
using AmusementPark.Application.Features.ParkZones.Queries;
using AmusementPark.Application.Features.ParkZones.Results;
using AmusementPark.Core.Domain.Images;
using AmusementPark.Core.Domain.Parks;

namespace AmusementPark.Application.Features.ParkZones.Handlers;

public sealed class GetParkZonesByParkIdQueryHandler : IQueryHandler<GetParkZonesByParkIdQuery, ApplicationResult<IReadOnlyCollection<ParkZoneListResult>>>
{
    private readonly IParkZoneRepository parkZoneRepository;
    private readonly IParkRepository parkRepository;
    private readonly IParkItemRepository parkItemRepository;
    private readonly IImageRepository imageRepository;

    public GetParkZonesByParkIdQueryHandler(
        IParkZoneRepository parkZoneRepository,
        IParkRepository parkRepository,
        IParkItemRepository parkItemRepository,
        IImageRepository imageRepository)
    {
        this.parkZoneRepository = parkZoneRepository;
        this.parkRepository = parkRepository;
        this.parkItemRepository = parkItemRepository;
        this.imageRepository = imageRepository;
    }

    public async Task<ApplicationResult<IReadOnlyCollection<ParkZoneListResult>>> HandleAsync(GetParkZonesByParkIdQuery query, CancellationToken cancellationToken = default)
    {
        if (string.IsNullOrWhiteSpace(query.ParkId))
        {
            return ApplicationResult<IReadOnlyCollection<ParkZoneListResult>>.Failure(ParkApplicationErrors.ParkNotExists());
        }

        string parkId = query.ParkId.Trim();
        Park? park = await this.parkRepository.GetByIdAsync(parkId, query.IncludeHidden, cancellationToken);
        if (park is null)
        {
            return ApplicationResult<IReadOnlyCollection<ParkZoneListResult>>.Failure(ParkApplicationErrors.ParkNotExists());
        }

        IReadOnlyCollection<ParkZone> zones = await this.parkZoneRepository.GetByParkIdAsync(parkId, cancellationToken);
        IReadOnlyDictionary<string, string> photoIdsByZoneId = await this.ResolvePhotoIdsByZoneIdAsync(parkId, query.IncludeHidden, cancellationToken);

        List<ParkZoneListResult> results = zones
            .Select(zone => new ParkZoneListResult
            {
                Zone = zone,
                PhotoImageId = !string.IsNullOrWhiteSpace(zone.Id) && photoIdsByZoneId.TryGetValue(zone.Id, out string? photoImageId) ? photoImageId : null,
            })
            .ToList();

        return ApplicationResult<IReadOnlyCollection<ParkZoneListResult>>.Success(results);
    }

    // Photo représentative d'une zone : les images ne peuvent pas appartenir à une
    // zone, donc on réutilise la règle des cartes lieux (image principale publiée,
    // sinon première photo publiée, catégorie ParkItem — jamais un logo) sur les
    // lieux de la zone, dans l'ordre alphabétique déjà utilisé par l'explorateur.
    private async Task<IReadOnlyDictionary<string, string>> ResolvePhotoIdsByZoneIdAsync(string parkId, bool includeHidden, CancellationToken cancellationToken)
    {
        IReadOnlyCollection<ParkItem> parkItems = await this.parkItemRepository.GetByParkIdAsync(parkId, includeHidden, cancellationToken);

        List<ParkItem> candidates = parkItems
            .Where(item => includeHidden || item.IsVisible)
            .Where(static item => !string.IsNullOrWhiteSpace(item.Id) && !string.IsNullOrWhiteSpace(item.ZoneId))
            .ToList();

        if (candidates.Count == 0)
        {
            return new Dictionary<string, string>(StringComparer.Ordinal);
        }

        List<string> itemIds = candidates
            .Select(static item => item.Id!)
            .Distinct(StringComparer.Ordinal)
            .ToList();

        IReadOnlyDictionary<string, string> mainImageIds = await this.imageRepository.GetMainImageIdsByOwnersAsync(
            ImageOwnerType.ParkItem,
            itemIds,
            ImageCategory.ParkItem,
            publishedOnly: !includeHidden,
            cancellationToken);

        Dictionary<string, string> photoIdsByZoneId = new Dictionary<string, string>(StringComparer.Ordinal);

        foreach (IGrouping<string, ParkItem> zoneItems in candidates.GroupBy(static item => item.ZoneId!, StringComparer.Ordinal))
        {
            ParkItem? representativeItem = zoneItems
                .OrderBy(static item => item.Name, StringComparer.OrdinalIgnoreCase)
                .ThenBy(static item => item.Id, StringComparer.Ordinal)
                .FirstOrDefault(item => mainImageIds.ContainsKey(item.Id!));

            if (representativeItem is not null)
            {
                photoIdsByZoneId[zoneItems.Key] = mainImageIds[representativeItem.Id!];
            }
        }

        return photoIdsByZoneId;
    }
}
