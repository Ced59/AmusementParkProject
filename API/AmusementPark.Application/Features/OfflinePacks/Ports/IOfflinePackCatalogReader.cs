using AmusementPark.Application.Features.OfflinePacks.Models;

namespace AmusementPark.Application.Features.OfflinePacks.Ports;

/// <summary>Read one park, not a bulk catalogue export. Null means missing or ineligible.</summary>
public interface IOfflinePackCatalogReader
{
    Task<OfflinePackCatalogProjection?> ReadAsync(string parkId, string locale, CancellationToken cancellationToken);
}
