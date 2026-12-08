using System.Text.RegularExpressions;

namespace AmusementPark.Application.Features.OfflinePacks.Models;

/// <summary>Internal job identity, never accepted directly from an HTTP download.</summary>
public sealed record OfflinePackBuildRequest(string ParkId, string RevisionId, long RevisionSequence, string Locale, string Tier)
{
    private static readonly Regex Id = new(@"\A[A-Za-z0-9][A-Za-z0-9_-]{0,95}\z", RegexOptions.CultureInvariant);
    public bool IsValid() => ParkId is not null && RevisionId is not null && Id.IsMatch(ParkId)
        && Id.IsMatch(RevisionId) && RevisionSequence is > 0 and <= int.MaxValue
        && Locale is "fr" or "en" or "de" or "es" or "it" or "nl" or "pl" or "pt"
        && Tier == "essential";
    public string IdempotencyKey => IsValid()
        ? $"offline-pack:v1:{ParkId}:{RevisionId}:{RevisionSequence}:{Locale}:{Tier}"
        : throw new FormatException("pack_request");
}
