namespace AmusementPark.Core.OfflinePacks.Readiness;

/// <summary>Internal drain state. None of these values is a public response or a lock.</summary>
public enum OfflinePackDrainDecision
{
    Blocked,
    DrainedAwaitingGenerationLock,
    PurgeEligible
}
