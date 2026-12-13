using AmusementPark.Application.Features.OfflinePacks.Models;
using AmusementPark.Application.Features.OfflinePacks.Services;
using Xunit;

namespace AmusementPark.Application.Tests.Features.OfflinePacks;

public sealed class OfflinePackDetachedPublicationTransitionTests
{
    [Fact]
    public void DetachKeepsReplayProofAndOnlyNewApprovedIdentityCanAdvance()
    {
        OfflinePackPublication first = Publication(1);
        OfflinePackPublication second = Publication(2);
        OfflinePackPublicationState state = OfflinePackPublicationTransition.Next(new(first, null), second)!;
        OfflinePackDetachedPublication detached = Assert.IsType<OfflinePackDetachedPublication>(
            OfflinePackDetachedPublicationTransition.Detach(state, Candidate(second)));
        Assert.True(OfflinePackDetachedPublicationTransition.IsValid(detached));
        Assert.True(OfflinePackDetachedPublicationTransition.IsCommitted(detached, first.Request));
        Assert.True(OfflinePackDetachedPublicationTransition.IsCommitted(detached, second.Request));
        Assert.False(OfflinePackDetachedPublicationTransition.IsCommitted(detached, second.Request with { Locale = "en" }));
        Assert.False(OfflinePackDetachedPublicationTransition.IsCommitted(detached, second.Request with { RevisionSequence = 99 }));
        Assert.Null(OfflinePackDetachedPublicationTransition.Next(detached, second));
        Assert.Null(OfflinePackDetachedPublicationTransition.Next(detached, Publication(3) with { Request = second.Request with { RevisionSequence = 3 } }));
        Assert.Null(OfflinePackDetachedPublicationTransition.Next(detached, Publication(3) with { ApprovalStamp = null }));
        OfflinePackPublicationState next = Assert.IsType<OfflinePackPublicationState>(
            OfflinePackDetachedPublicationTransition.Next(detached, Publication(3)));
        Assert.Equal(detached.Retired.ToArray(), next.Retired.ToArray());
        Assert.Null(next.Previous);
    }

    [Fact]
    public void StaleCandidateLegacyPointerAndInvalidLedgerFailClosed()
    {
        OfflinePackPublication first = Publication(1);
        OfflinePackPublication second = Publication(2);
        OfflinePackPublicationState current = new(second, null);
        Assert.Null(OfflinePackDetachedPublicationTransition.Detach(current, Candidate(first)));
        Assert.Null(OfflinePackDetachedPublicationTransition.Detach(current,
            Candidate(second) with { EnvelopeSha256 = new string('f', 64) }));
        Assert.Null(OfflinePackDetachedPublicationTransition.Detach(new(second, first), Candidate(second)));
        Assert.Null(OfflinePackDetachedPublicationTransition.Detach(
            new(second with { ApprovalStamp = null }, null), Candidate(second)));
        OfflinePackDetachedPublication bad = new(second.Request,
            new[] { new OfflinePackRetiredRevision("r1", 1, true) });
        Assert.False(OfflinePackDetachedPublicationTransition.IsValid(bad));
        Assert.Null(OfflinePackDetachedPublicationTransition.Next(bad, Publication(3)));
        Assert.False(OfflinePackDetachedPublicationTransition.IsCommitted(bad, first.Request));
    }

    [Fact]
    public void FullHistoryNeverForgetsAnIdentityToMakeRoom()
    {
        int maximum = OfflinePackPublicationTransition.MaximumRetiredRevisions;
        OfflinePackPublication current = Publication(maximum + 1);
        OfflinePackPublicationState state = new(current, null)
        {
            Retired = Enumerable.Range(1, maximum)
                .Select(i => new OfflinePackRetiredRevision($"r{i}", i, true)).ToArray()
        };
        Assert.Null(OfflinePackDetachedPublicationTransition.Detach(state, Candidate(current)));
    }

    private static OfflinePackEvictionCandidate Candidate(OfflinePackPublication p) =>
        new(p.Request, p.Envelope.Sha256, 200, 2);

    private static OfflinePackPublication Publication(int revision) =>
        new(new("fixture-park", $"r{revision}", revision, "fr", "essential"), Object('a'), Object('b'), new string('c', 64))
        { ProjectionSha256 = new string('1', 64), ApprovalStamp = new string('2', 64) };

    private static OfflinePackObjectReference Object(char value)
    {
        string hash = new(value, 64);
        return new($"v1/sha256/{hash[..2]}/{hash}", hash, 100);
    }
}
