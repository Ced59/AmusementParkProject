using System.Text.RegularExpressions;
using AmusementPark.Application.Features.OfflinePacks.Models;
using AmusementPark.Core.OfflinePacks.Publication;

namespace AmusementPark.Application.Features.OfflinePacks.Services;

public static class OfflinePackPublicationTransition
{
    // Bounded metadata per scope; refuse at the limit rather than silently forget
    // anti-replay history. A scalable admission/history policy remains a separate gate.
    public const int MaximumRetiredRevisions = OfflinePackGenerationEligibility.MaximumRetiredRevisions;
    private static readonly Regex RevisionId = new(@"\A[A-Za-z0-9][A-Za-z0-9_-]{0,95}\z", RegexOptions.CultureInvariant);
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

    /// <summary>Validate both legacy pointers and metadata-only retired identities.
    /// A malformed ledger cannot authorize publication or storage reclamation.</summary>
    public static bool IsValidState(OfflinePackPublicationState state)
    {
        if (!IsValid(state.Current) || state.Retired.Count > MaximumRetiredRevisions)
        {
            return false;
        }
        OfflinePackPublication current = state.Current;
        long upper = current.Request.RevisionSequence;
        HashSet<string> ids = new(StringComparer.Ordinal) { current.Request.RevisionId };
        if (state.Previous is { } previous)
        {
            if (!IsValid(previous) || !SameScope(current.Request, previous.Request)
                || previous.Request.RevisionSequence >= upper || !ids.Add(previous.Request.RevisionId))
            {
                return false;
            }
            upper = previous.Request.RevisionSequence;
        }
        long last = 0;
        foreach (OfflinePackRetiredRevision retired in state.Retired)
        {
            if (retired.RevisionId is null || !RevisionId.IsMatch(retired.RevisionId)
                || retired.RevisionSequence <= last || retired.RevisionSequence >= upper
                || !ids.Add(retired.RevisionId))
            {
                return false;
            }
            last = retired.RevisionSequence;
        }
        return true;
    }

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
        if (!IsValidState(state) || !SameScope(current.Request, candidate.Request))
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
        if (!CanAdvance(state, candidate.Request))
        {
            return null;
        }
        // The atomic pointer replacement drops old object references, but never
        // deletes objects. Only separately fenced cleanup may reclaim unreferenced
        // hashes. Known old job identities remain replayable, never republishable.
        List<OfflinePackRetiredRevision> history = new(state.Retired);
        if (state.Previous is { } previous)
        {
            history.Add(Retire(previous));
        }
        history.Add(Retire(current));
        return new(candidate, null) { Retired = history.ToArray() };
    }

    /// <summary>Evaluate a new identity against an already validated active ledger.
    /// Identical logical retries are handled separately by Next.</summary>
    public static bool CanAdvance(OfflinePackPublicationState state, OfflinePackBuildRequest request)
    {
        OfflinePackBuildRequest current = state.Current.Request;
        IEnumerable<string> usedIds = state.Retired.Select(x => x.RevisionId).Append(current.RevisionId);
        if (state.Previous is { } previous)
        {
            usedIds = usedIds.Append(previous.Request.RevisionId);
        }
        return request.IsValid() && OfflinePackGenerationEligibility.CanAdvance(
            (current.ParkId, current.Locale, current.Tier), (request.ParkId, request.Locale, request.Tier),
            current.RevisionSequence, request.RevisionSequence, request.RevisionId,
            usedIds, state.Retired.Count, state.Previous is null ? 1 : 2);
    }

    private static OfflinePackRetiredRevision Retire(OfflinePackPublication value) =>
        new(value.Request.RevisionId, value.Request.RevisionSequence, HasApprovalBinding(value));
}
