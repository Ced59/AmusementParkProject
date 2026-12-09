using System.Text.RegularExpressions;

namespace AmusementPark.Application.Features.OfflinePacks.Models;

public sealed record OfflinePackReadRequest(string ParkId, string Locale, string Tier,
    string Platform, string AppVersion, IReadOnlySet<string> Capabilities)
{
    private static readonly Regex Version = new(@"\A(0|[1-9][0-9]{0,5})\.(0|[1-9][0-9]{0,5})\.(0|[1-9][0-9]{0,5})\z",
        RegexOptions.CultureInvariant);

    public bool IsValid() => OfflinePackBuildRequest.IsValidScope(ParkId, Locale, Tier)
        && Platform is "android" or "ios" && AppVersion is not null && Version.IsMatch(AppVersion)
        && Capabilities is not null && Capabilities.Count is > 0 and <= 6
        && Capabilities.All(x => x is "catalog" or "map" or "plan" or "hours" or "pricing" or "restrictions");
}
