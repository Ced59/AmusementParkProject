using AmusementPark.Application.Features.OfflinePacks.Models;
using AmusementPark.Application.Features.OfflinePacks.Services;
using Xunit;

namespace AmusementPark.Application.Tests.Features.OfflinePacks;

public sealed class OfflinePackPublicationTransitionTests
{
    [Fact]
    public void AdvancePreservesPreviousAndRejectsRollback()
    {
        OfflinePackPublication first = Candidate(1);
        OfflinePackPublicationState state = Assert.IsType<OfflinePackPublicationState>(OfflinePackPublicationTransition.Next(null, first));
        OfflinePackPublication second = Candidate(2);
        OfflinePackPublicationState advanced = Assert.IsType<OfflinePackPublicationState>(OfflinePackPublicationTransition.Next(state, second));
        Assert.Equal(first, advanced.Previous);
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
