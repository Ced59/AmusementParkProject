using System.Text.RegularExpressions;

namespace AmusementPark.Application.Features.OfflinePacks.Readiness;

/// <summary>Exact immutable identity resolved by the server, including the independently
/// qualified projection and the signed envelope. Never trust values supplied as client evidence.</summary>
public sealed record OfflinePackReadIdentity(string ParkId, string Locale, string Tier,
    string RevisionId, long RevisionSequence, string EnvelopeSha256, string ProjectionSha256)
{
    private static readonly Regex Id = new(@"\A[A-Za-z0-9][A-Za-z0-9_-]{0,95}\z", RegexOptions.CultureInvariant);
    private static readonly Regex Sha256 = new(@"\A[a-f0-9]{64}\z", RegexOptions.CultureInvariant);

    public bool IsValid() =>
        ParkId is not null && Id.IsMatch(ParkId)
        && RevisionId is not null && Id.IsMatch(RevisionId)
        && Locale is "fr" or "en" or "es" or "it" or "de" or "nl" or "pl" or "pt"
        && Tier is "essential" or "complete"
        && RevisionSequence is > 0 and <= int.MaxValue
        && EnvelopeSha256 is not null && Sha256.IsMatch(EnvelopeSha256)
        && ProjectionSha256 is not null && Sha256.IsMatch(ProjectionSha256);
}
