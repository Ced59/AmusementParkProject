namespace AmusementPark.Application.Features.OfflinePacks.Models;

/// <summary>One externally enrolled public key for a bounded APF Dev reception.</summary>
public sealed record OfflinePackDeviceGrant(string ParkId, string AppVersion, string PublicKeySpki,
    DateTimeOffset ValidFromUtc, DateTimeOffset ExpiresAtUtc);
