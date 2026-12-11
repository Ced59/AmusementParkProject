namespace AmusementPark.Application.Features.OfflinePacks.Models;

/// <summary>One current revision; Previous is read only for compatibility with legacy
/// documents until an advancing publication atomically detaches it. Retired metadata
/// preserves known revision identities without retaining content-addressed objects.</summary>
public sealed record OfflinePackPublicationState(OfflinePackPublication Current, OfflinePackPublication? Previous)
{
    public IReadOnlyList<OfflinePackRetiredRevision> Retired { get; init; } = Array.Empty<OfflinePackRetiredRevision>();
}
