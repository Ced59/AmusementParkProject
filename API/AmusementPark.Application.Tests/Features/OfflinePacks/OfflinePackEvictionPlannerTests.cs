using AmusementPark.Application.Features.OfflinePacks.Models;
using AmusementPark.Application.Features.OfflinePacks.Services;
using Xunit;

namespace AmusementPark.Application.Tests.Features.OfflinePacks;

public sealed class OfflinePackEvictionPlannerTests
{
    [Fact]
    public void CountsOnlyExclusiveObjectsNotExistingOrphansOrRepeatedReferences()
    {
        OfflinePackPublication first = Publication("park-a", 1, 'a', 'b') with
        { AdditionalChunks = new[] { new OfflinePackPublishedChunk("items.json.gz", Object('b')) } };
        OfflinePackPublication second = Publication("park-b", 1, 'a', 'c');
        OfflinePackPublicationState[] states = { new(first, null), new(second, null) };
        OfflinePackEvictionCandidate candidate = Assert.IsType<OfflinePackEvictionCandidate>(
            OfflinePackEvictionPlanner.Select(states, Reservations("abcd"), new HashSet<OfflinePackBuildRequest> { first.Request }));
        Assert.Equal(first.Request, candidate.Request);
        Assert.Equal(first.Envelope.Sha256, candidate.EnvelopeSha256);
        Assert.Equal(100L, candidate.ReclaimableBytes);
        Assert.Equal(1, candidate.ReclaimableObjects);
    }

    [Fact]
    public void SelectsMaximumExclusiveBytesWithStableTieBreak()
    {
        OfflinePackPublication first = Publication("park-a", 1, 'a', 'b');
        OfflinePackPublication second = Publication("park-b", 1, 'a', 'c');
        OfflinePackPublication third = Publication("park-c", 1, 'd', 'e');
        HashSet<OfflinePackBuildRequest> permitted = new() { first.Request, second.Request, third.Request };
        OfflinePackPublicationState[] states = { new(second, null), new(third, null), new(first, null) };
        Assert.Equal(third.Request, OfflinePackEvictionPlanner.Select(states, Reservations("abcde"), permitted)?.Request);
        permitted.Remove(third.Request);
        Assert.Equal(first.Request, OfflinePackEvictionPlanner.Select(states, Reservations("abcde"), permitted)?.Request);
        Assert.Equal(first.Request, OfflinePackEvictionPlanner.Select(states.Reverse().ToArray(), Reservations("abcde"), permitted)?.Request);
    }

    [Fact]
    public void RequiresExactPermissionAndDoesNotEvictLegacyOrFullySharedPacks()
    {
        OfflinePackPublication first = Publication("park-a", 2, 'a', 'b');
        OfflinePackPublication second = Publication("park-b", 1, 'a', 'b');
        Assert.Null(OfflinePackEvictionPlanner.Select(new[] { new OfflinePackPublicationState(first, null) },
            Reservations("ab"), new HashSet<OfflinePackBuildRequest> { first.Request with { RevisionSequence = 1 } }));
        Assert.Null(OfflinePackEvictionPlanner.Select(new[] { new OfflinePackPublicationState(first, null), new OfflinePackPublicationState(second, null) },
            Reservations("ab"), new HashSet<OfflinePackBuildRequest> { first.Request, second.Request }));
        OfflinePackPublication previous = Publication("park-a", 1, 'a', 'c');
        Assert.Null(OfflinePackEvictionPlanner.Select(new[] { new OfflinePackPublicationState(first, previous) },
            Reservations("abc"), new HashSet<OfflinePackBuildRequest> { first.Request }));
        Assert.Null(OfflinePackEvictionPlanner.Select(new[] { new OfflinePackPublicationState(first with { ProjectionSha256 = null, ApprovalStamp = null }, null) },
            Reservations("ab"), new HashSet<OfflinePackBuildRequest> { first.Request }));
    }

    [Fact]
    public void ProtectsPreviousObjectsOfOtherScopesAndFailsClosedOnInvalidInventory()
    {
        OfflinePackPublication first = Publication("park-a", 1, 'a', 'b');
        OfflinePackPublication second = Publication("park-b", 2, 'c', 'd');
        OfflinePackPublication previous = Publication("park-b", 1, 'a', 'b');
        OfflinePackPublicationState[] states = { new(first, null), new(second, previous) };
        HashSet<OfflinePackBuildRequest> permitted = new() { first.Request };
        Assert.Null(OfflinePackEvictionPlanner.Select(states, Reservations("abcd"), permitted));
        Assert.Throws<FormatException>(() => OfflinePackEvictionPlanner.Select(states, Reservations("abc"), permitted));
        Assert.Throws<FormatException>(() => OfflinePackEvictionPlanner.Select(states, Reservations("abcd"),
            new HashSet<OfflinePackBuildRequest> { first.Request with { RevisionId = "../bad" } }));
    }

    private static OfflinePackPublication Publication(string park, int revision, char catalog, char envelope) =>
        new(new(park, $"r{revision}", revision, "fr", "essential"), Object(catalog), Object(envelope), new string('f', 64))
        { ProjectionSha256 = new string('1', 64), ApprovalStamp = new string('2', 64) };

    private static OfflinePackStorageReservation[] Reservations(string keys) =>
        keys.Select(x => new OfflinePackStorageReservation(new string(x, 64), 100)).ToArray();

    private static OfflinePackObjectReference Object(char key)
    {
        OfflinePackStorageReservation reservation = new(new string(key, 64), 100);
        return new(reservation.Key, reservation.Sha256, reservation.Length);
    }
}
