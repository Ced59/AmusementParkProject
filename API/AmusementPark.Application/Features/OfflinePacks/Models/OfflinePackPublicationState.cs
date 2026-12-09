namespace AmusementPark.Application.Features.OfflinePacks.Models;

/// <summary>Atomic pointer state: keep the current and immediately previous qualified revision.
/// Older content-addressed objects are not deleted by this transition.</summary>
public sealed record OfflinePackPublicationState(OfflinePackPublication Current, OfflinePackPublication? Previous);
