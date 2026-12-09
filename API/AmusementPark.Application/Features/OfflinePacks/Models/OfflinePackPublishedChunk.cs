namespace AmusementPark.Application.Features.OfflinePacks.Models;

/// <summary>Maps a signed relative chunk path to a private content-addressed object.</summary>
public sealed record OfflinePackPublishedChunk(string Path, OfflinePackObjectReference Object);
