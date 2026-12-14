using AmusementPark.Application.Features.OfflinePacks.Models;

namespace AmusementPark.Application.Features.OfflinePacks.Services;

/// <summary>Fail closed on incomplete/inconsistent inventory. Preserve current and legacy previous
/// pointers and all shared references. Retired metadata has no object references. No deletion by prefix or age alone.</summary>
public static class OfflinePackCleanupPlanner
{
    // Every actual published scope needs its own signed envelope in the object budget.
    // This is a conservative scan ceiling, not a new storage or admission entitlement.
    public const int MaximumScopes = OfflinePackStorageLimits.MaximumObjects;
    public const int MaximumBatch = 16;

    public static IReadOnlyList<OfflinePackStorageReservation> Plan(
        IReadOnlyList<OfflinePackPublicationState> states,
        IReadOnlyList<OfflinePackStorageReservation> reservations)
    {
        if (states.Count > MaximumScopes || reservations.Count > OfflinePackStorageLimits.MaximumObjects)
        {
            throw new FormatException("pack_cleanup_inventory");
        }
        Dictionary<string, OfflinePackStorageReservation> byHash = new Dictionary<string, OfflinePackStorageReservation>(StringComparer.Ordinal);
        long total = 0;
        foreach (OfflinePackStorageReservation reservation in reservations)
        {
            if (!OfflinePackStorageLimits.IsValid(reservation.Sha256, reservation.Length)
                || !byHash.TryAdd(reservation.Sha256, reservation))
            {
                throw new FormatException("pack_cleanup_reservation");
            }
            total = checked(total + reservation.Length);
        }
        if (total > OfflinePackStorageLimits.MaximumReservedBytes)
        {
            throw new FormatException("pack_cleanup_budget");
        }

        HashSet<string> retained = new HashSet<string>(StringComparer.Ordinal);
        HashSet<(string, string, string)> scopes = new HashSet<(string, string, string)>();
        foreach (OfflinePackPublicationState state in states)
        {
            if (!OfflinePackPublicationTransition.IsValidState(state))
            {
                throw new FormatException("pack_cleanup_publication_state");
            }
            OfflinePackPublication current = state.Current;
            if (!scopes.Add((current.Request.ParkId, current.Request.Locale, current.Request.Tier)))
            {
                throw new FormatException("pack_cleanup_scope");
            }
            Protect(current);
            if (state.Previous is { } previous)
            {
                if (!OfflinePackPublicationTransition.SameScope(current.Request, previous.Request)
                    || previous.Request.RevisionSequence >= current.Request.RevisionSequence)
                {
                    throw new FormatException("pack_cleanup_revision");
                }
                Protect(previous);
            }
        }
        return reservations.Where(r => !retained.Contains(r.Sha256))
            .OrderBy(r => r.Sha256, StringComparer.Ordinal).Take(MaximumBatch).ToArray();

        void Protect(OfflinePackPublication publication)
        {
            if (!OfflinePackPublicationTransition.IsValid(publication))
            {
                throw new FormatException("pack_cleanup_publication");
            }
            foreach (OfflinePackObjectReference reference in new[] { publication.Catalog, publication.Envelope }
                .Concat(publication.AdditionalChunks.Select(c => c.Object)))
            {
                if (!byHash.TryGetValue(reference.Sha256, out OfflinePackStorageReservation reservation)
                    || reservation.Length != reference.Length || reservation.Key != reference.Key)
                {
                    throw new FormatException("pack_cleanup_missing_reference");
                }
                retained.Add(reference.Sha256);
            }
        }
    }
}
