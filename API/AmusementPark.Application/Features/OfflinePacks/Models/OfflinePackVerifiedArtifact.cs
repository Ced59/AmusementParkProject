using Apf.Mobile.PackContracts;

namespace AmusementPark.Application.Features.OfflinePacks.Models;

/// <summary>Internal cryptographic verification result, not a serving authorization.
/// The read caller must still hold its fence and recheck current rights/visibility.</summary>
public sealed record OfflinePackVerifiedArtifact(OfflinePackPublication Publication,
    PackManifestV1 Manifest, byte[] EnvelopeBytes, DateTimeOffset EvidenceExpiresAtUtc);
