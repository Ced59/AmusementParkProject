namespace AmusementPark.Application.Features.OfflinePacks.Models;

/// <summary>Opaque durable source generations, not timestamps or visitor-supplied values.
/// Both components must match the independently qualified publication before serving.</summary>
public sealed record OfflinePackLiveSourceStamp(string Global, string Park);
