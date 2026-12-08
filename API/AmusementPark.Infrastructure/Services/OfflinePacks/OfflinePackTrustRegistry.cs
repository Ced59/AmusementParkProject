namespace AmusementPark.Infrastructure.Services.OfflinePacks;

internal sealed record OfflinePackTrustRegistry(DateTimeOffset ValidUntilUtc, OfflinePackTrustKey[] Keys, string[] Revoked);
