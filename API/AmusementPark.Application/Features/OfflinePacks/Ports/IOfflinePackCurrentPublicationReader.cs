using AmusementPark.Application.Features.OfflinePacks.Models;

namespace AmusementPark.Application.Features.OfflinePacks.Ports;

/// <summary>Bounded internal current-pointer lookup, independent of generation.
/// No authorization, no fallback to previous, no URLs, no job scheduling.</summary>
public interface IOfflinePackCurrentPublicationReader
{
    Task<OfflinePackPublication?> ReadCurrentAsync(string parkId, string locale, string tier,
        CancellationToken cancellationToken);
}
