namespace AmusementPark.Application.Features.OfflinePacks.Models;

/// <summary>Historical identity only. No object references or serving authorization.
/// The approved bit preserves successful job replay without keeping pack bytes.</summary>
public sealed record OfflinePackRetiredRevision(string RevisionId, long RevisionSequence, bool WasApproved);
