using AmusementPark.Application.Features.OfflinePacks.Models;
using AmusementPark.Application.Features.OfflinePacks.Services;
using Xunit;

namespace AmusementPark.Application.Tests.Features.OfflinePacks;

public sealed class OfflinePackPublicationTransitionTests
{
    [Fact]
    public void AdvanceRetiresIdentityWithoutRetainingObjectsAndRejectsRollback()
    {
        OfflinePackPublication first = Candidate(1);
        OfflinePackPublicationState state = Assert.IsType<OfflinePackPublicationState>(OfflinePackPublicationTransition.Next(null, first));
        OfflinePackPublication second = Candidate(2);
        OfflinePackPublicationState advanced = Assert.IsType<OfflinePackPublicationState>(OfflinePackPublicationTransition.Next(state, second));
        Assert.Null(advanced.Previous);
        Assert.Equal(new OfflinePackRetiredRevision(first.Request.RevisionId, 1, true), Assert.Single(advanced.Retired));
        Assert.Equal(second, advanced.Current);
        Assert.Null(OfflinePackPublicationTransition.Next(advanced, first));
        Assert.Null(OfflinePackPublicationTransition.Next(advanced, Candidate(2) with
        { Request = second.Request with { RevisionId = "conflicting" } }));
        Assert.Null(OfflinePackPublicationTransition.Next(advanced, Candidate(3) with
        { Request = Candidate(3).Request with { RevisionId = first.Request.RevisionId } }));
        Assert.Null(OfflinePackPublicationTransition.Next(advanced, Candidate(3) with
        { Request = Candidate(3).Request with { Locale = "en" } }));
    }

    [Fact]
    public void LegacyPreviousIsProtectedUntilAdvanceAndItsKnownIdentityIsRetained()
    {
        OfflinePackPublication first = Candidate(1) with { ProjectionSha256 = null, ApprovalStamp = null };
        OfflinePackPublication second = Candidate(2);
        OfflinePackPublicationState legacy = new(second, first);
        Assert.Same(legacy, OfflinePackPublicationTransition.Next(legacy, second));
        OfflinePackPublicationState next = Assert.IsType<OfflinePackPublicationState>(
            OfflinePackPublicationTransition.Next(legacy, Candidate(3)));
        Assert.Null(next.Previous);
        Assert.Equal(new[] { new OfflinePackRetiredRevision("r1", 1, false),
            new OfflinePackRetiredRevision("r2", 2, true) }, next.Retired.ToArray());
        Assert.Null(OfflinePackPublicationTransition.Next(next, Candidate(4) with
        { Request = Candidate(4).Request with { RevisionId = "r1" } }));
        Assert.Null(OfflinePackPublicationTransition.Next(next with
        { Retired = new[] { new OfflinePackRetiredRevision("r3", 1, true) } }, Candidate(4)));
    }

    [Fact]
    public void BoundedHistoryFailsClosedWithoutForgettingIdentities()
    {
        int maximum = OfflinePackPublicationTransition.MaximumRetiredRevisions;
        OfflinePackPublicationState full = new(Candidate(maximum + 1), null)
        {
            Retired = Enumerable.Range(1, maximum).Select(i =>
                new OfflinePackRetiredRevision($"r{i}", i, true)).ToArray()
        };
        Assert.True(OfflinePackPublicationTransition.IsValidState(full));
        Assert.Null(OfflinePackPublicationTransition.Next(full, Candidate(maximum + 2)));
        Assert.Same(full, OfflinePackPublicationTransition.Next(full, full.Current));
    }

    [Fact]
    public void IdenticalPayloadRetryKeepsOriginalEnvelopeAndRejectsConflictingContent()
    {
        OfflinePackPublication first = Candidate(1);
        OfflinePackPublicationState state = OfflinePackPublicationTransition.Next(null, first)!;
        Assert.Same(state, OfflinePackPublicationTransition.Next(state, first with { Envelope = Object('d') }));
        Assert.Null(OfflinePackPublicationTransition.Next(state, first with { PayloadSha256 = new string('e', 64) }));
        Assert.Null(OfflinePackPublicationTransition.Next(state, first with { Catalog = Object('f') }));
        Assert.Null(OfflinePackPublicationTransition.Next(null, first with { Catalog = Object('a') with { Key = "../private" } }));
    }

    [Fact]
    public void MissingMalformedOrChangedApprovalBindingCannotPublish()
    {
        OfflinePackPublication candidate = Candidate(1);
        OfflinePackPublicationState state = OfflinePackPublicationTransition.Next(null, candidate)!;
        OfflinePackPublication legacy = candidate with { ProjectionSha256 = null, ApprovalStamp = null };
        Assert.True(OfflinePackPublicationTransition.IsValid(legacy));
        Assert.False(OfflinePackPublicationTransition.HasApprovalBinding(legacy));
        Assert.Null(OfflinePackPublicationTransition.Next(null, legacy));
        Assert.Null(OfflinePackPublicationTransition.Next(null, candidate with { ApprovalStamp = null }));
        Assert.Null(OfflinePackPublicationTransition.Next(null, candidate with { ProjectionSha256 = "bad" }));
        Assert.Null(OfflinePackPublicationTransition.Next(state, candidate with { ProjectionSha256 = new string('3', 64) }));
        Assert.Null(OfflinePackPublicationTransition.Next(state, candidate with { ApprovalStamp = new string('4', 64) }));
        // Never retroactively qualify an unbound pointer at the same sequence.
        Assert.Null(OfflinePackPublicationTransition.Next(new(legacy, null), candidate));
        Assert.NotNull(OfflinePackPublicationTransition.Next(new(legacy, null), Candidate(2)));
    }

    private static OfflinePackPublication Candidate(int revision) => new(
        new OfflinePackBuildRequest("fixture-park", $"r{revision}", revision, "fr", "essential"),
        Object('a'), Object('b'), new string('c', 64))
        { ProjectionSha256 = new string('1', 64), ApprovalStamp = new string('2', 64) };

    private static OfflinePackObjectReference Object(char value)
    {
        string hash = new(value, 64);
        return new($"v1/sha256/{hash[..2]}/{hash}", hash, 100);
    }
}
