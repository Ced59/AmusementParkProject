using System.Text.RegularExpressions;
using System.Security.Cryptography;
using System.Text;
using System.Text.Json.Serialization;

namespace AmusementPark.Application.Features.OfflinePacks.Models;

/// <summary>Internal job identity, never accepted directly from an HTTP download.</summary>
public sealed record OfflinePackBuildRequest(string ParkId, string RevisionId, long RevisionSequence, string Locale, string Tier)
{
    private static readonly Regex Id = new(@"\A[A-Za-z0-9][A-Za-z0-9_-]{0,95}\z", RegexOptions.CultureInvariant);
    public static bool IsValidScope(string parkId, string locale, string tier) =>
        parkId is not null && Id.IsMatch(parkId)
        && locale is "fr" or "en" or "de" or "es" or "it" or "nl" or "pl" or "pt"
        && tier is "essential" or "complete";

    public bool IsValid() => IsValidScope(ParkId, Locale, Tier) && RevisionId is not null
        && Id.IsMatch(RevisionId) && RevisionSequence is > 0 and <= int.MaxValue;
    [JsonIgnore]
    public string IdempotencyKey => IsValid()
        ? "offline-pack:v1:" + Convert.ToHexString(SHA256.HashData(Encoding.UTF8.GetBytes(
            FormattableString.Invariant($"{ParkId}:{RevisionId}:{RevisionSequence}:{Locale}:{Tier}")))).ToLowerInvariant()
        : throw new FormatException("pack_request");
}
