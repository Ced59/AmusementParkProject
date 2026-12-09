namespace AmusementPark.Application.Features.OfflinePacks.Models;

/// <summary>Private content-addressed object, not a public download URL.</summary>
public sealed record OfflinePackObjectReference(string Key, string Sha256, long Length);
