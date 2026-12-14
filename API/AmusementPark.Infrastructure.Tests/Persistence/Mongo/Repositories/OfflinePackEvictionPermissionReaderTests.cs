using AmusementPark.Application.Features.OfflinePacks.Models;
using AmusementPark.Application.Features.OfflinePacks.Services;
using AmusementPark.Infrastructure.Persistence.Mongo.Repositories;
using MongoDB.Bson;
using Xunit;

namespace AmusementPark.Infrastructure.Tests.Persistence.Mongo.Repositories;

public sealed class OfflinePackEvictionPermissionReaderTests
{
    [Fact]
    public void BootstrapSnapshotIsStrictlyDisabledVersionOneAndContainsNoPermission()
    {
        BsonDocument snapshot = OfflinePackEvictionPermissionWriter.CreateDisabledSnapshot();
        Assert.True(OfflinePackEvictionPermissionReader.TryDecodeSnapshot(snapshot, out long version,
            out bool enabled, out HashSet<OfflinePackBuildRequest> revisions));
        Assert.Equal(1L, version);
        Assert.False(enabled);
        Assert.Empty(revisions);
        Assert.Empty(OfflinePackEvictionPermissionReader.Decode(snapshot));
    }

    [Fact]
    public void OnlyExactExplicitSnapshotIdentitiesAreAllowed()
    {
        BsonDocument snapshot = Snapshot(Identity("fixture-park", "r2", 2L), Identity("fixture-other", "r1", 1));
        IReadOnlySet<OfflinePackBuildRequest> permitted = OfflinePackEvictionPermissionReader.Decode(snapshot);
        Assert.Equal(2, permitted.Count);
        Assert.Contains(new OfflinePackBuildRequest("fixture-park", "r2", 2, "fr", "essential"), permitted);
        Assert.DoesNotContain(new OfflinePackBuildRequest("fixture-park", "r2", 3, "fr", "essential"), permitted);
        Assert.DoesNotContain(new OfflinePackBuildRequest("fixture-park", "r3", 2, "fr", "essential"), permitted);
        Assert.Empty(OfflinePackEvictionPermissionReader.Decode(null));
        snapshot["enabled"] = false;
        Assert.Empty(OfflinePackEvictionPermissionReader.Decode(snapshot));
        Assert.False(OfflinePackEvictionPermissionReader.TryDecodeSnapshot(snapshot, out _, out _, out _));
        snapshot["revisions"] = new BsonArray();
        Assert.True(OfflinePackEvictionPermissionReader.TryDecodeSnapshot(snapshot, out long version, out bool enabled, out _));
        Assert.Equal(1L, version);
        Assert.False(enabled);
    }

    [Fact]
    public void AnyMalformedOrAmbiguousEntryRejectsEntireSnapshot()
    {
        foreach (BsonValue value in new BsonValue[] { BsonNull.Value, new BsonString("2"), new BsonDouble(2), new BsonInt64(0), new BsonInt64((long)int.MaxValue + 1) })
        {
            BsonDocument bad = Identity("fixture-other", "r2", 2);
            bad["revisionSequence"] = value;
            Assert.Empty(OfflinePackEvictionPermissionReader.Decode(Snapshot(Identity("fixture-park", "r1", 1), bad)));
        }
        Assert.Empty(OfflinePackEvictionPermissionReader.Decode(Snapshot(Identity("fixture-park", "r1", 1), Identity("fixture-park", "r2", 2))));
        Assert.Empty(OfflinePackEvictionPermissionReader.Decode(Snapshot(Identity("fixture-park", "r1", 1), Identity("fixture-park", "r1", 1))));
        Assert.Empty(OfflinePackEvictionPermissionReader.Decode(Snapshot(Identity("fixture-park", "../bad", 1))));
        BsonDocument unknown = Identity("fixture-park", "r1", 1);
        unknown["unexpected"] = true;
        Assert.Empty(OfflinePackEvictionPermissionReader.Decode(Snapshot(unknown)));
        BsonDocument ambiguous = Snapshot(Identity("fixture-park", "r1", 1));
        ambiguous["_id"] = "EVICTION-V1";
        Assert.Empty(OfflinePackEvictionPermissionReader.Decode(ambiguous));
        ambiguous["_id"] = OfflinePackEvictionPermissionReader.SnapshotId;
        ambiguous["enabled"] = new BsonArray { true };
        Assert.Empty(OfflinePackEvictionPermissionReader.Decode(ambiguous));
    }

    [Fact]
    public void SnapshotVersionMustBeAnExactPositiveInt64()
    {
        foreach (BsonValue version in new BsonValue[] { BsonNull.Value, new BsonInt32(1), new BsonInt64(0), new BsonDouble(1), new BsonString("1") })
        {
            BsonDocument snapshot = Snapshot(Identity("fixture-park", "r1", 1));
            snapshot["version"] = version;
            Assert.Empty(OfflinePackEvictionPermissionReader.Decode(snapshot));
        }
    }

    [Fact]
    public void BoundIsCheckedBeforeReadingAnyIdentity()
    {
        BsonDocument[] entries = Enumerable.Range(1, OfflinePackCleanupPlanner.MaximumScopes + 1)
            .Select(i => Identity(FormattableString.Invariant($"park-{i}"), "r1", 1)).ToArray();
        Assert.Equal(OfflinePackCleanupPlanner.MaximumScopes,
            OfflinePackEvictionPermissionReader.Decode(Snapshot(entries[..^1])).Count);
        Assert.Empty(OfflinePackEvictionPermissionReader.Decode(Snapshot(entries)));
    }

    private static BsonDocument Snapshot(params BsonDocument[] entries) => new()
    {
        { "_id", OfflinePackEvictionPermissionReader.SnapshotId },
        { "version", 1L },
        { "enabled", true },
        { "revisions", new BsonArray(entries) }
    };

    private static BsonDocument Identity(string park, string revision, BsonValue sequence) => new()
    {
        { "parkId", park }, { "locale", "fr" }, { "tier", "essential" },
        { "revisionId", revision }, { "revisionSequence", sequence }
    };
}
