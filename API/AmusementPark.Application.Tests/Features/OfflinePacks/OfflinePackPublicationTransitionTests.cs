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

    private static OfflinePackPublication Candidate(int revision) => new(
        new OfflinePackBuildRequest("fixture-park", $"r{revision}", revision, "fr", "essential"),
        Object('a'), Object('b'), new string('c', 64));

    private static OfflinePackObjectReference Object(char value)
    {
        string hash = new(value, 64);
        return new($"v1/sha256/{hash[..2]}/{hash}", hash, 100);
    }
}
