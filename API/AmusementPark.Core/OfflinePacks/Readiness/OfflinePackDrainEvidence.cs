namespace AmusementPark.Core.OfflinePacks.Readiness;

/// <summary>Internal snapshot from a future distributed fence, not client input.
/// An expired lease is not proof that its stream has actually closed.</summary>
public sealed record OfflinePackDrainEvidence(
    OfflinePackReadIdentity? Publication,
    long? ClosedAdmissionEpoch,
    long? ObservedDrainEpoch,
    bool? AdmissionClosed,
    bool? ReaderAccountingComplete,
    int? ActiveReaderCount,
    bool? AllReaderTerminationsConfirmed,
    bool? NoDirectLinksIssued,
    DateTimeOffset? LatestLinkExpiryUtc,
    bool? GenerationMutexHeld,
    bool? ClockTrusted,
    DateTimeOffset? EvidenceExpiresAtUtc);
