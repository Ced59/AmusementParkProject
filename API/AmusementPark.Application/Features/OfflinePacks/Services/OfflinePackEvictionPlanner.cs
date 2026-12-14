using AmusementPark.Application.Features.OfflinePacks.Models;

namespace AmusementPark.Application.Features.OfflinePacks.Services;

/// <summary>Pure bounded selection, under the same complete inventory contract as cleanup.
/// An independent cache policy must supply exact permitted revisions. No mutation or deletion.</summary>
public static class OfflinePackEvictionPlanner
{
    public static OfflinePackEvictionCandidate? Select(
        IReadOnlyList<OfflinePackPublicationState> states,
        IReadOnlyList<OfflinePackStorageReservation> reservations,
        IReadOnlySet<OfflinePackBuildRequest> permitted,
        IReadOnlySet<OfflinePackBuildRequest>? fullHistory = null)
    {
        if (permitted.Count > OfflinePackCleanupPlanner.MaximumScopes || permitted.Any(x => !x.IsValid()))
        {
            throw new FormatException("pack_eviction_permission");
        }

        // Reuse the complete fail-closed validation; its orphan batch is irrelevant here.
        _ = OfflinePackCleanupPlanner.Plan(states, reservations);
        if (fullHistory is not null && (fullHistory.Count > states.Count
            || !fullHistory.IsSubsetOf(states.Select(x => x.Current.Request).ToHashSet())))
        {
            throw new FormatException("pack_eviction_history_inventory");
        }
        Dictionary<string, int> references = new(StringComparer.Ordinal);
        foreach (OfflinePackPublicationState state in states)
        {
            Count(state.Current);
            if (state.Previous is { } previous)
            {
                Count(previous);
            }
        }

        List<OfflinePackEvictionCandidate> candidates = new();
        foreach (OfflinePackPublicationState state in states)
        {
            OfflinePackPublication current = state.Current;
            // Do not infer permission from age, visibility, lack of traffic or storage pressure.
            // Legacy previous pointers require a separate migration before eviction.
            if (state.Previous is not null || !permitted.Contains(current.Request)
                || state.Retired.Count >= OfflinePackPublicationTransition.MaximumRetiredRevisions
                || fullHistory?.Contains(current.Request) == true
                || !OfflinePackPublicationTransition.HasApprovalBinding(current))
            {
                continue;
            }

            OfflinePackObjectReference[] exclusive = References(current)
                .Where(x => references[x.Sha256] == 1).ToArray();
            if (exclusive.Length == 0)
            {
                continue;
            }

            candidates.Add(new(current.Request, current.Envelope.Sha256,
                exclusive.Sum(x => x.Length), exclusive.Length));
        }

        return candidates.OrderByDescending(x => x.ReclaimableBytes)
            .ThenByDescending(x => x.ReclaimableObjects)
            .ThenBy(x => x.Request.ParkId, StringComparer.Ordinal)
            .ThenBy(x => x.Request.Locale, StringComparer.Ordinal)
            .ThenBy(x => x.Request.Tier, StringComparer.Ordinal)
            .FirstOrDefault();

        void Count(OfflinePackPublication publication)
        {
            foreach (OfflinePackObjectReference reference in References(publication))
            {
                references[reference.Sha256] = references.GetValueOrDefault(reference.Sha256) + 1;
            }
        }
    }

    private static IEnumerable<OfflinePackObjectReference> References(OfflinePackPublication publication) =>
        new[] { publication.Catalog, publication.Envelope }
            .Concat(publication.AdditionalChunks.Select(x => x.Object))
            .DistinctBy(x => x.Sha256, StringComparer.Ordinal);
}
