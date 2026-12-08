using System.Text.RegularExpressions;
using AmusementPark.Application.Features.OfflinePacks.Models;

namespace AmusementPark.Application.Features.OfflinePacks.Services;

public static class OfflinePackPublicationTransition
{
    private static readonly Regex Hash = new(@"\A[a-f0-9]{64}\z", RegexOptions.CultureInvariant);

    public static bool SameScope(OfflinePackBuildRequest left, OfflinePackBuildRequest right) =>
        left.ParkId == right.ParkId && left.Locale == right.Locale && left.Tier == right.Tier;

    public static bool IsValid(OfflinePackPublication value) =>
        value.Request.IsValid() && IsHash(value.PayloadSha256)
        && ((value.ProjectionSha256 is null && value.ApprovalStamp is null) || HasApprovalBinding(value))
        && ValidObject(value.Catalog) && ValidObject(value.Envelope)
        && value.AdditionalChunks.Count <= (value.Request.Tier == "complete" ? 3 + OfflinePackMediaPolicy.MaximumAssets : 3)
        && value.AdditionalChunks.Count(x => x.Path.StartsWith("images/", StringComparison.Ordinal)) <= OfflinePackMediaPolicy.MaximumImages
        && value.AdditionalChunks.Count(x => x.Path.StartsWith("plans/", StringComparison.Ordinal)) <= OfflinePackMediaPolicy.MaximumPlans
        && value.AdditionalChunks.Select(x => x.Path).Distinct(StringComparer.Ordinal).Count() == value.AdditionalChunks.Count
        && value.AdditionalChunks.All(x => (x.Path is "items.json.gz" or "points.json.gz" or "zones.json.gz"
            || value.Request.Tier == "complete" && OfflinePackMediaPolicy.IsPath(x.Path)) && ValidObject(x.Object));

    public static bool HasApprovalBinding(OfflinePackPublication value) =>
        IsHash(value.ProjectionSha256) && IsHash(value.ApprovalStamp);

    public static bool IsApprovalBinding(string? projectionSha256, string? approvalStamp) =>
        IsHash(projectionSha256) && IsHash(approvalStamp);

    private static bool IsHash(string? value) => value is not null && Hash.IsMatch(value);

    private static bool ValidObject(OfflinePackObjectReference value) =>
        value is not null && IsHash(value.Sha256) && value.Length is > 0 and <= 256 * 1024
        && value.Key == $"v1/sha256/{value.Sha256[..2]}/{value.Sha256}";

    /// <summary>Returns null for conflict/rollback, same state for identical logical retry,
    /// or next state for an advancing revision. ECDSA envelope bytes may differ on retries;
    /// retain the original committed envelope when payload and catalogue are identical.</summary>
    public static OfflinePackPublicationState? Next(OfflinePackPublicationState? state, OfflinePackPublication candidate)
    {
        if (!IsValid(candidate) || !HasApprovalBinding(candidate))
        {
            return null;
        }
        if (state is null)
        {
            return new(candidate, null);
        }
        OfflinePackPublication current = state.Current;
        if (!SameScope(current.Request, candidate.Request))
        {
            return null;
        }
        if (current.Request == candidate.Request)
        {
            return current.PayloadSha256 == candidate.PayloadSha256 && current.Catalog == candidate.Catalog
                && current.ProjectionSha256 == candidate.ProjectionSha256 && current.ApprovalStamp == candidate.ApprovalStamp
                && current.AdditionalChunks.OrderBy(x => x.Path, StringComparer.Ordinal)
                    .SequenceEqual(candidate.AdditionalChunks.OrderBy(x => x.Path, StringComparer.Ordinal))
                ? state : null;
        }
        if (candidate.Request.RevisionSequence <= current.Request.RevisionSequence
            || candidate.Request.RevisionId == current.Request.RevisionId
            || candidate.Request.RevisionId == state.Previous?.Request.RevisionId)
        {
            return null;
        }
        return new(candidate, current);
    }
}
