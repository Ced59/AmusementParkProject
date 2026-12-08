namespace AmusementPark.Application.Features.OfflinePacks.Readiness;

/// <summary>Server-internal, short-lived evidence assembled by future IMP-016 adapters.
/// Missing or uncertain evidence must not be converted to true. A publication pointer
/// alone is not evidence of current rights, visibility, integrity or compatibility.</summary>
public sealed record OfflinePackReadEvidence(
    OfflinePackReadIdentity? Current,
    OfflinePackReadIdentity? Qualified,
    bool? PubliclyVisible,
    bool? PilotEnabled,
    bool? ClockTrusted,
    bool? CurrentRightsVerified,
    bool? TrustAndCompatibilityVerified,
    bool? ObjectsVerified,
    bool? NotWithdrawn,
    DateTimeOffset? EvidenceExpiresAtUtc);
