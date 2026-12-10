namespace AmusementPark.Core.OfflinePacks.Readiness;

/// <summary>Independent pure decision, to be invoked within the same distributed
/// fence that closes admission and protects the generation/maintenance transition.
/// Never substitute an expired lease or timeout for proof of stream termination.</summary>
public static class OfflinePackDrainPolicy
{
    public static OfflinePackDrainDecision Evaluate(
        OfflinePackReadIdentity? requested,
        long requestedClosedEpoch,
        OfflinePackDrainEvidence? evidence,
        DateTimeOffset nowUtc)
    {
        if (requested is null || !requested.IsValid() || requestedClosedEpoch <= 0
            || evidence is null || evidence.Publication != requested
            || evidence.ClosedAdmissionEpoch != requestedClosedEpoch
            || evidence.ObservedDrainEpoch != requestedClosedEpoch
            || evidence.AdmissionClosed != true || evidence.ClockTrusted != true
            || evidence.ReaderAccountingComplete != true || evidence.ActiveReaderCount != 0
            || evidence.AllReaderTerminationsConfirmed != true
            || evidence.EvidenceExpiresAtUtc is not DateTimeOffset expires || expires <= nowUtc)
        {
            return OfflinePackDrainDecision.Blocked;
        }

        // Inconsistent or missing link inventory never becomes proof of safety.
        bool linksDrained = evidence.NoDirectLinksIssued switch
        {
            true => evidence.LatestLinkExpiryUtc is null,
            false => evidence.LatestLinkExpiryUtc is DateTimeOffset deadline && deadline <= nowUtc,
            _ => false
        };
        if (!linksDrained)
        {
            return OfflinePackDrainDecision.Blocked;
        }

        return evidence.GenerationMutexHeld == true
            ? OfflinePackDrainDecision.PurgeEligible
            : OfflinePackDrainDecision.DrainedAwaitingGenerationLock;
    }
}
