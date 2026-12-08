namespace AmusementPark.Application.Features.OfflinePacks.Readiness;

/// <summary>Independent pure decision boundary. This is not an endpoint, proof loader,
/// cache or authorization to expose a pack. All future public read paths must resolve
/// fresh server evidence and hold the read fence before invoking it.</summary>
public static class OfflinePackReadPolicy
{
    public static OfflinePackReadDecision Evaluate(
        OfflinePackReadIdentity? requested, OfflinePackReadEvidence? evidence, DateTimeOffset nowUtc)
    {
        if (evidence?.PubliclyVisible != true)
        {
            return OfflinePackReadDecision.Hidden;
        }

        if (requested is null || !requested.IsValid()
            || evidence.Current != requested || evidence.Qualified != requested
            || evidence.PilotEnabled != true || evidence.ClockTrusted != true
            || evidence.CurrentRightsVerified != true || evidence.TrustAndCompatibilityVerified != true
            || evidence.ObjectsVerified != true || evidence.NotWithdrawn != true
            || evidence.EvidenceExpiresAtUtc is not DateTimeOffset expiry || expiry <= nowUtc)
        {
            return OfflinePackReadDecision.OnlineOnly;
        }

        return OfflinePackReadDecision.Available;
    }
}
