namespace AmusementPark.Core.OfflinePacks.Publication;

/// <summary>Shared generation and publication rule for a validated revision ledger.
/// A detached ledger retains every used identity; an active ledger must also have
/// room to retire its live pointers. Never discard an identity to admit a revision.</summary>
public static class OfflinePackGenerationEligibility
{
    public const int MaximumRetiredRevisions = 4096;

    public static bool CanAdvance(
        (string ParkId, string Locale, string Tier) scope,
        (string ParkId, string Locale, string Tier) candidateScope,
        long highWater, long candidateSequence, string candidateRevisionId,
        IEnumerable<string> usedRevisionIds, int retiredCount, int additionalRetiredCount) =>
        scope == candidateScope
        && highWater is > 0 and <= int.MaxValue
        && candidateSequence > highWater && candidateSequence <= int.MaxValue
        && !string.IsNullOrEmpty(candidateRevisionId)
        && retiredCount is >= 0 and <= MaximumRetiredRevisions
        && additionalRetiredCount is >= 0 and <= 2
        && retiredCount <= MaximumRetiredRevisions - additionalRetiredCount
        && !usedRevisionIds.Contains(candidateRevisionId, StringComparer.Ordinal);
}
