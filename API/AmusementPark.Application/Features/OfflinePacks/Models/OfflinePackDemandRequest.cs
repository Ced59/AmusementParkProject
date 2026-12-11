namespace AmusementPark.Application.Features.OfflinePacks.Models;

/// <summary>Requested scope only. Revision identity, rights and digests are never supplied by a caller.</summary>
public sealed record OfflinePackDemandRequest(string ParkId, string Locale, string Tier)
{
    public bool IsValid() => OfflinePackBuildRequest.IsValidScope(ParkId, Locale, Tier);
}
