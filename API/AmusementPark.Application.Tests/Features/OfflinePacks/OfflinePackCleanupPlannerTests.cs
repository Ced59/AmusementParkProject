using AmusementPark.Application.Features.OfflinePacks.Models;
using AmusementPark.Application.Features.OfflinePacks.Services;
using Xunit;

namespace AmusementPark.Application.Tests.Features.OfflinePacks;

public sealed class OfflinePackCleanupPlannerTests
{
    [Fact]
    public void ProtectsCurrentPreviousAndSharedObjectsAndBoundsBatch()
    {
        OfflinePackPublication old = Publication(1, 'a', 'b');
        OfflinePackPublication current = Publication(2, 'a', 'c');
        List<OfflinePackStorageReservation> reservations = new List<OfflinePackStorageReservation> { Reservation('a'), Reservation('b'), Reservation('c') };
        reservations.AddRange(Enumerable.Range(1, 25).Select(n => new OfflinePackStorageReservation(n.ToString("x64"), 100)));
        IReadOnlyList<OfflinePackStorageReservation> planned = OfflinePackCleanupPlanner.Plan(new[] { new OfflinePackPublicationState(current, old) }, reservations);
        Assert.Equal(16, planned.Count);
        Assert.All(planned, x => Assert.DoesNotContain(x.Sha256, new[] { old.Catalog.Sha256, old.Envelope.Sha256, current.Envelope.Sha256 }));
        Assert.Equal(planned.OrderBy(x => x.Sha256, StringComparer.Ordinal), planned);
    }

    [Fact]
    public void AdvancingCurrentOnlyProtectsSharedHashesAndMakesOldExclusiveObjectEligible()
    {
        OfflinePackPublication old = Publication(1, 'a', 'b') with
        { ProjectionSha256 = new string('1', 64), ApprovalStamp = new string('2', 64) };
        OfflinePackPublication current = Publication(2, 'a', 'c') with
        { ProjectionSha256 = new string('1', 64), ApprovalStamp = new string('2', 64) };
        OfflinePackPublicationState next = Assert.IsType<OfflinePackPublicationState>(
            OfflinePackPublicationTransition.Next(new(old, null), current));
        Assert.Null(next.Previous);
        Assert.Equal(Reservation('b'), Assert.Single(OfflinePackCleanupPlanner.Plan(new[] { next },
            new[] { Reservation('a'), Reservation('b'), Reservation('c') })));
        // A second scope referencing the old envelope protects that shared hash.
        OfflinePackPublication shared = Publication(1, 'b', 'c') with
        { Request = new OfflinePackBuildRequest("other-park", "r1", 1, "fr", "essential") };
        Assert.Empty(OfflinePackCleanupPlanner.Plan(new[] { next, new OfflinePackPublicationState(shared, null) },
            new[] { Reservation('a'), Reservation('b'), Reservation('c') }));
        Assert.Throws<FormatException>(() => OfflinePackCleanupPlanner.Plan(new[] { next with
        { Retired = new[] { new OfflinePackRetiredRevision("r2", 1, true) } } },
            new[] { Reservation('a'), Reservation('b'), Reservation('c') }));
    }

    [Fact]
    public void MoreThanPilotScopeLimitProtectsLateSharedReferences()
    {
        OfflinePackPublicationState[] states = Enumerable.Range(1, 40).Select(i =>
        {
            OfflinePackPublication value = Publication(1, 'a', i == 40 ? 'c' : 'b');
            return new OfflinePackPublicationState(value with
            { Request = value.Request with { ParkId = $"fixture-park-{i:D3}" } }, null);
        }).ToArray();
        OfflinePackStorageReservation[] reservations = new[] { Reservation('a'), Reservation('b'), Reservation('c'), Reservation('d') };
        Assert.Equal(Reservation('d'), Assert.Single(OfflinePackCleanupPlanner.Plan(states, reservations)));
        OfflinePackPublicationState[] oversized = Enumerable.Range(1, OfflinePackCleanupPlanner.MaximumScopes + 1)
            .Select(i =>
            {
                OfflinePackPublication value = Publication(1, 'a', 'b');
                return new OfflinePackPublicationState(value with
                { Request = value.Request with { ParkId = $"fixture-park-{i:D3}" } }, null);
            }).ToArray();
        Assert.Throws<FormatException>(() => OfflinePackCleanupPlanner.Plan(oversized, reservations));
    }

    [Fact]
    public void MissingReferenceOrMalformedInventoryStopsAllCleanup()
    {
        OfflinePackPublication current = Publication(2, 'a', 'b');
        OfflinePackPublicationState[] states = new[] { new OfflinePackPublicationState(current, null) };
        Assert.Throws<FormatException>(() => OfflinePackCleanupPlanner.Plan(states, new[] { Reservation('a') }));
        Assert.Throws<FormatException>(() => OfflinePackCleanupPlanner.Plan(states,
            new[] { Reservation('a'), Reservation('b') with { Length = 99 } }));
        Assert.Throws<FormatException>(() => OfflinePackCleanupPlanner.Plan(Array.Empty<OfflinePackPublicationState>(),
            new[] { Reservation('a'), Reservation('a') }));
        Assert.Throws<FormatException>(() => OfflinePackCleanupPlanner.Plan(Array.Empty<OfflinePackPublicationState>(),
            new[] { new OfflinePackStorageReservation("../other", 100) }));
    }

    private static OfflinePackPublication Publication(int n, char catalog, char envelope) =>
        new(new("fixture-park", $"r{n}", n, "fr", "essential"), Object(catalog), Object(envelope), new string('d',64));
    private static OfflinePackStorageReservation Reservation(char c) => new(new string(c,64),100);
    private static OfflinePackObjectReference Object(char c)
    {
        OfflinePackStorageReservation r = Reservation(c);
        return new(r.Key,r.Sha256,r.Length);
    }
}
