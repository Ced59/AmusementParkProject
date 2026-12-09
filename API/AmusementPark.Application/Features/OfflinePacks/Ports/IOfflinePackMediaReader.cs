using AmusementPark.Application.Features.OfflinePacks.Models;

namespace AmusementPark.Application.Features.OfflinePacks.Ports;

/// <summary>Read bounded, already-published APF-managed images and official plans only.
/// No external URL fetch, variant creation, private assets or map tile harvesting.</summary>
public interface IOfflinePackMediaReader
{
    Task<IReadOnlyList<OfflinePackMediaAsset>> ReadAsync(OfflinePackCatalogProjection projection,
        string locale, CancellationToken cancellationToken);
}
