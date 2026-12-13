using AmusementPark.Application.Features.OfflinePacks.Models;

namespace AmusementPark.Application.Features.OfflinePacks.Services;

/// <summary>Pure transitions for detached scopes. The last committed identity is
/// retained in the same bounded history as earlier revisions.</summary>
public static class OfflinePackDetachedPublicationTransition
{
    public static bool IsValid(OfflinePackDetachedPublication state)
    {
        if (!state.LastRequest.IsValid() || state.Retired.Count is 0
            or > OfflinePackPublicationTransition.MaximumRetiredRevisions)
        {
            return false;
        }
        HashSet<string> ids = new(StringComparer.Ordinal);
        long last = 0;
        foreach (OfflinePackRetiredRevision item in state.Retired)
        {
            if (!(state.LastRequest with { RevisionId = item.RevisionId,
                    RevisionSequence = item.RevisionSequence }).IsValid()
                || item.RevisionSequence <= last || !ids.Add(item.RevisionId))
            {
                return false;
            }
            last = item.RevisionSequence;
        }
        OfflinePackRetiredRevision final = state.Retired[^1];
        return final.RevisionId == state.LastRequest.RevisionId
            && final.RevisionSequence == state.LastRequest.RevisionSequence && final.WasApproved;
    }

    public static OfflinePackDetachedPublication? Detach(
        OfflinePackPublicationState state, OfflinePackEvictionCandidate candidate)
    {
        if (!OfflinePackPublicationTransition.IsValidState(state) || state.Previous is not null
            || state.Current.Request != candidate.Request
            || state.Current.Envelope.Sha256 != candidate.EnvelopeSha256
            || !OfflinePackPublicationTransition.HasApprovalBinding(state.Current)
            || state.Retired.Count >= OfflinePackPublicationTransition.MaximumRetiredRevisions)
        {
            return null;
        }
        return new(state.Current.Request, state.Retired.Append(new OfflinePackRetiredRevision(
            state.Current.Request.RevisionId, state.Current.Request.RevisionSequence, true)).ToArray());
    }

    public static bool IsCommitted(OfflinePackDetachedPublication state, OfflinePackBuildRequest request) =>
        IsValid(state) && request.IsValid()
        && OfflinePackPublicationTransition.SameScope(state.LastRequest, request)
        && state.Retired.Any(x => x.WasApproved && x.RevisionId == request.RevisionId
            && x.RevisionSequence == request.RevisionSequence);

    public static OfflinePackPublicationState? Next(
        OfflinePackDetachedPublication state, OfflinePackPublication candidate)
    {
        if (!IsValid(state) || !OfflinePackPublicationTransition.IsValid(candidate)
            || !OfflinePackPublicationTransition.HasApprovalBinding(candidate)
            || !OfflinePackPublicationTransition.SameScope(state.LastRequest, candidate.Request)
            || candidate.Request.RevisionSequence <= state.LastRequest.RevisionSequence
            || state.Retired.Any(x => x.RevisionId == candidate.Request.RevisionId))
        {
            return null;
        }
        return new(candidate, null) { Retired = state.Retired.ToArray() };
    }
}
