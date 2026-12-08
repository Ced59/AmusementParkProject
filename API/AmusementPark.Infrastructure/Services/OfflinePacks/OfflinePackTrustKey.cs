namespace AmusementPark.Infrastructure.Services.OfflinePacks;

internal sealed record OfflinePackTrustKey(string Id, string SpkiBase64Url, DateTimeOffset NotBeforeUtc, DateTimeOffset NotAfterUtc);
