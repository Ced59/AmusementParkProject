using System.Diagnostics;
using System.Security.Cryptography;
using System.Text.Json;
using AmusementPark.Application.Features.BackgroundJobs.Models;
using AmusementPark.Application.Features.OfflinePacks.Ports;
using AmusementPark.Application.Features.OfflinePacks.Services;
using AmusementPark.Application.Features.Parks.Services;
using AmusementPark.Core.Domain.Parks;
using AmusementPark.Core.Domain.Images;
using AmusementPark.Infrastructure.Configuration.Images;
using AmusementPark.Infrastructure.Persistence.Mongo.Documents.Images;
using AmusementPark.Infrastructure.Configuration.Mongo;
using AmusementPark.Infrastructure.Persistence.Mongo.Documents.Parks;
using AmusementPark.Infrastructure.Persistence.Mongo.Documents.Common;
using AmusementPark.Infrastructure.Persistence.Mongo.Documents.BackgroundJobs;
using Apf.Mobile.PackContracts;
using Moq;
using AmusementPark.Application.Features.OfflinePacks.Models;
using AmusementPark.Infrastructure.Persistence.Mongo.Repositories;
using AmusementPark.Infrastructure.Services.OfflinePacks;
using Minio;
using Minio.DataModel.Args;
using MongoDB.Bson;
using MongoDB.Driver;
using Xunit;
using Xunit.Abstractions;

namespace AmusementPark.Infrastructure.Tests.Services.OfflinePacks;

public sealed class OfflinePackIntegrationTests(ITestOutputHelper output)
{
    [OfflinePackIntegrationFact]
    public async Task EssentialZoneWriterClosesAdmissionAndWaitsForReaderExitBeforeMutation()
    {
        using CancellationTokenSource timeout = new(TimeSpan.FromSeconds(60));
        CancellationToken ct = timeout.Token;
        IMongoDatabase db = CreateFixtureDatabase();
        MongoDbSettings settings = new() { OfflinePackSourceFenceEnabled = true };
        ParkZoneRepository repository = new(db, settings);
        ParkZone zone = new() { Id = "fixture-zone", ParkId = "fixture-park", Name = "First", IsVisible = true };
        IMongoCollection<BsonDocument> state = db.GetCollection<BsonDocument>("offlinePackServingState");
        FilterDefinition<BsonDocument> identity = Builders<BsonDocument>.Filter.Eq("_id", "pilot-v1");
        await Assert.ThrowsAsync<InvalidOperationException>(() => repository.CreateAsync(zone, ct));
        Assert.Null(await repository.GetByIdAsync(zone.Id, ct));
        await state.InsertOneAsync(new BsonDocument
        {
            { "_id", "pilot-v1" }, { "sourceEpoch", 1L }, { "admissionOpen", true }, { "sourceSnapshotFrozen", true }
        }, cancellationToken: ct);
        OfflinePackGenerationLock mutex = new(db);
        await using (IAsyncDisposable? reader = await mutex.TryAcquireAsync(ct))
        {
            Assert.NotNull(reader);
            await Assert.ThrowsAsync<InvalidOperationException>(() => repository.CreateAsync(zone, ct));
            Assert.Null(await repository.GetByIdAsync(zone.Id, ct));
            BsonDocument closed = await state.Find(identity).SingleAsync(ct);
            Assert.False(closed["admissionOpen"].AsBoolean);
            Assert.Equal(2L, closed["sourceEpoch"].AsInt64);
        }
        ParkZone created = await repository.CreateAsync(zone, ct);
        Assert.Equal("First", created.Name);
        created.Name = "Second";
        ParkZone? updated = await repository.UpdateAsync(created.Id, created, ct);
        Assert.NotNull(updated);
        Assert.Equal("Second", updated.Name);
        Assert.True(await repository.DeleteAsync(created.Id, ct));
        Assert.Null(await repository.GetByIdAsync(created.Id, ct));
        Assert.False((await state.Find(identity).SingleAsync(ct))["admissionOpen"].AsBoolean);
        await using IAsyncDisposable? released = await mutex.TryAcquireAsync(ct);
        Assert.NotNull(released);
    }

    [OfflinePackIntegrationFact]
    public async Task DisabledMutationNeedsNoStateAndUncertainEnabledDispatchRetainsMutex()
    {
        using CancellationTokenSource timeout = new(TimeSpan.FromSeconds(60));
        CancellationToken ct = timeout.Token;
        IMongoDatabase db = CreateFixtureDatabase();
        OfflinePackSourceMutation disabled = new(db, new MongoDbSettings());
        Assert.Equal(12, await disabled.RunAsync(() => Task.FromResult(12), ct));
        await db.GetCollection<BsonDocument>("offlinePackServingState").InsertOneAsync(new BsonDocument
        {
            { "_id", "pilot-v1" }, { "sourceEpoch", 10L }, { "admissionOpen", false }, { "sourceSnapshotFrozen", false }
        }, cancellationToken: ct);
        OfflinePackSourceMutation guarded = new(db, new MongoDbSettings { OfflinePackSourceFenceEnabled = true });
        await Assert.ThrowsAnyAsync<OperationCanceledException>(() =>
            guarded.RunAsync(() => Task.CompletedTask, new CancellationToken(true)));
        await Assert.ThrowsAsync<IOException>(() =>
            guarded.RunAsync(() => Task.FromException(new IOException("unknown write outcome")), ct));
        OfflinePackGenerationLock mutex = new(db);
        Assert.Null(await mutex.TryAcquireAsync(ct));
    }

    [OfflinePackIntegrationFact]
    public async Task EvictionPermissionBootstrapIsDisabledAndNeverResetsExistingSnapshot()
    {
        using CancellationTokenSource timeout = new(TimeSpan.FromSeconds(90));
        CancellationToken ct = timeout.Token;
        IMongoDatabase db = CreateFixtureDatabase();
        IMongoDatabase approvalDb = CreateFixtureDatabase();
        OfflinePackEvictionPermissionWriter writer = new(db, approvalDb);
        OfflinePackEvictionPermissionReader reader = new(approvalDb);
        OfflinePackGenerationLock mutex = new(db);
        IMongoCollection<BsonDocument> approvals = approvalDb.GetCollection<BsonDocument>("offlinePackEvictionPermissions")
            .WithReadPreference(ReadPreference.Primary).WithReadConcern(ReadConcern.Majority)
            .WithWriteConcern(WriteConcern.WMajority);
        FilterDefinition<BsonDocument> filter = Builders<BsonDocument>.Filter.Eq("_id", "eviction-v1");

        using (CancellationTokenSource cancelled = new())
        {
            cancelled.Cancel();
            await Assert.ThrowsAnyAsync<OperationCanceledException>(() => writer.TryInitializeDisabledAsync(cancelled.Token));
        }
        await using (IAsyncDisposable? held = await mutex.TryAcquireAsync(ct))
        {
            Assert.NotNull(held);
            Assert.False(await writer.TryInitializeDisabledAsync(ct));
            Assert.Null(await approvals.Find(filter).FirstOrDefaultAsync(ct));
        }

        Assert.True(await writer.TryInitializeDisabledAsync(ct));
        Assert.False(await writer.TryInitializeDisabledAsync(ct));
        Assert.Empty(await reader.ReadPermittedAsync(ct));
        BsonDocument initial = await approvals.Find(filter).SingleAsync(ct);
        Assert.Equal(OfflinePackEvictionPermissionWriter.CreateDisabledSnapshot(), initial);
        Assert.Equal(0L, await db.GetCollection<BsonDocument>("offlinePackEvictionPermissions")
            .CountDocumentsAsync(Builders<BsonDocument>.Filter.Empty, cancellationToken: ct));

        OfflinePackBuildRequest request = new("fixture-park", "fixture-r2", 2, "fr", "essential");
        Assert.True(await writer.TryReplaceAsync(1, true, new[] { request }, ct));
        Assert.False(await writer.TryInitializeDisabledAsync(ct));
        Assert.Contains(request, await reader.ReadPermittedAsync(ct));
        Assert.Equal(2L, (await approvals.Find(filter).SingleAsync(ct))["version"].AsInt64);

        // A malformed existing document must not be repaired or reset by bootstrap.
        await approvals.UpdateOneAsync(filter, Builders<BsonDocument>.Update.Set("version", "bad"), cancellationToken: ct);
        Assert.False(await writer.TryInitializeDisabledAsync(ct));
        Assert.Equal("bad", (await approvals.Find(filter).SingleAsync(ct))["version"].AsString);
        Assert.Empty(await reader.ReadPermittedAsync(ct));
        await using IAsyncDisposable? released = await mutex.TryAcquireAsync(ct);
        Assert.NotNull(released);
        output.WriteLine("APF_OFFLINE_MONGO disabled bootstrap, contention and no reset passed (fixture only)");
    }

    [OfflinePackIntegrationFact]
    public async Task IndependentEvictionPermissionReaderUsesOnlyExactApprovalSnapshot()
    {
        using CancellationTokenSource timeout = new(TimeSpan.FromSeconds(90));
        CancellationToken ct = timeout.Token;
        IMongoDatabase db = CreateFixtureDatabase();
        IMongoDatabase approvalDb = CreateFixtureDatabase();
        OfflinePackEvictionPermissionReader reader = new(approvalDb);
        IMongoCollection<BsonDocument> approvals = approvalDb.GetCollection<BsonDocument>("offlinePackEvictionPermissions")
            .WithWriteConcern(WriteConcern.WMajority);
        IMongoCollection<BsonDocument> runtime = db.GetCollection<BsonDocument>("offlinePackEvictionPermissions");
        BsonDocument snapshot = new()
        {
            { "_id", "eviction-v1" }, { "version", 1L }, { "enabled", true },
            { "revisions", new BsonArray { new BsonDocument
                {
                    { "parkId", "fixture-park" }, { "locale", "fr" }, { "tier", "essential" },
                    { "revisionId", "fixture-r2" }, { "revisionSequence", 2L }
                } } }
        };
        await runtime.InsertOneAsync(snapshot, cancellationToken: ct);
        Assert.Empty(await reader.ReadPermittedAsync(ct));
        await approvals.InsertOneAsync(snapshot, cancellationToken: ct);
        IReadOnlySet<OfflinePackBuildRequest> permitted = await reader.ReadPermittedAsync(ct);
        Assert.Single(permitted);
        Assert.Contains(new OfflinePackBuildRequest("fixture-park", "fixture-r2", 2, "fr", "essential"), permitted);
        Assert.DoesNotContain(new OfflinePackBuildRequest("fixture-park", "fixture-r3", 3, "fr", "essential"), permitted);
        FilterDefinition<BsonDocument> filter = Builders<BsonDocument>.Filter.Eq("_id", "eviction-v1");
        OfflinePackEvictionPermissionWriter writer = new(db, approvalDb);
        OfflinePackBuildRequest request = new("fixture-park", "fixture-r2", 2, "fr", "essential");
        OfflinePackGenerationLock mutex = new(db);
        await using (IAsyncDisposable? held = await mutex.TryAcquireAsync(ct))
        {
            Assert.NotNull(held);
            Assert.False(await writer.TryReplaceAsync(1, false, Array.Empty<OfflinePackBuildRequest>(), ct));
            Assert.Contains(request, await reader.ReadPermittedAsync(ct));
        }
        Assert.False(await writer.TryReplaceAsync(1, false, new[] { request }, ct));
        Assert.True(await writer.TryReplaceAsync(1, false, Array.Empty<OfflinePackBuildRequest>(), ct));
        Assert.Empty(await reader.ReadPermittedAsync(ct));
        Assert.False(await writer.TryReplaceAsync(1, true, new[] { request }, ct));
        Assert.True(await writer.TryReplaceAsync(2, true, new[] { request }, ct));
        Assert.Contains(request, await reader.ReadPermittedAsync(ct));
        BsonDocument updated = await approvals.Find(filter).SingleAsync(ct);
        Assert.Equal(3L, updated["version"].AsInt64);
        // Deliberate out-of-protocol corruption, fixture administrator only.
        await approvals.UpdateOneAsync(filter, Builders<BsonDocument>.Update
            .Set("revisions.0.revisionSequence", "2"), cancellationToken: ct);
        Assert.Empty(await reader.ReadPermittedAsync(ct));
        Assert.False(await writer.TryReplaceAsync(3, false, Array.Empty<OfflinePackBuildRequest>(), ct));
        await using IAsyncDisposable? released = await mutex.TryAcquireAsync(ct);
        Assert.NotNull(released);
        output.WriteLine("APF_OFFLINE_MONGO independent exact eviction permissions, shared mutex, version CAS and fail-closed decoding passed (fixture only)");
    }

    [OfflinePackIntegrationFact]
    public async Task SourceWriterRechecksClosedEpochUnderMutexAndRejectsMalformedState()
    {
        using CancellationTokenSource timeout = new(TimeSpan.FromSeconds(90));
        CancellationToken ct = timeout.Token;
        IMongoDatabase db = CreateFixtureDatabase();
        IMongoCollection<BsonDocument> control = db.GetCollection<BsonDocument>("offlinePackServingState")
            .WithWriteConcern(WriteConcern.WMajority);
        FilterDefinition<BsonDocument> identity = Builders<BsonDocument>.Filter.Eq("_id", "pilot-v1");
        OfflinePackGenerationLock realMutex = new(db);
        MongoOfflinePackSourceWriteFence fence = new(db);
        Assert.Null(await fence.CloseAndTryEnterAsync(ct));
        await control.InsertOneAsync(new BsonDocument
        {
            { "_id", "pilot-v1" }, { "sourceEpoch", 1L },
            { "admissionOpen", new BsonArray { true } }, { "sourceSnapshotFrozen", true }
        }, cancellationToken: ct);
        Assert.Null(await fence.CloseAndTryEnterAsync(ct));
        Assert.True((await control.Find(identity).SingleAsync(ct))["admissionOpen"].IsBsonArray);
        await control.UpdateOneAsync(identity, Builders<BsonDocument>.Update.Set("admissionOpen", true), cancellationToken: ct);

        // A live reader holds the real shared mutex. Closing still invalidates admission,
        // but no writer handle may escape until that reader actually ends.
        await using (IAsyncDisposable? reader = await realMutex.TryAcquireAsync(ct))
        {
            Assert.NotNull(reader);
            Assert.Null(await fence.CloseAndTryEnterAsync(ct));
            BsonDocument closed = await control.Find(identity).SingleAsync(ct);
            Assert.Equal(2L, closed["sourceEpoch"].AsInt64);
            Assert.False(closed["admissionOpen"].AsBoolean);
        }

        // Fixture-only adversarial transition at the exact acquire boundary.
        // Reopening or advancing the epoch invalidates the previously observed state.
        foreach (bool reopen in new[] { true, false })
        {
            Mock<IOfflinePackGenerationLock> interleaving = new(MockBehavior.Strict);
            interleaving.Setup(x => x.TryAcquireAsync(It.IsAny<CancellationToken>()))
                .Returns(async (CancellationToken token) =>
                {
                    IAsyncDisposable? held = await realMutex.TryAcquireAsync(token);
                    Assert.NotNull(held);
                    await control.UpdateOneAsync(identity, Builders<BsonDocument>.Update
                        .Set("admissionOpen", reopen).Set("sourceSnapshotFrozen", reopen)
                        .Inc("sourceEpoch", 1L), cancellationToken: token);
                    return held;
                });
            Assert.Null(await new MongoOfflinePackSourceWriteFence(db, interleaving.Object).CloseAndTryEnterAsync(ct));
            await using (IAsyncDisposable? released = await realMutex.TryAcquireAsync(ct))
            {
                Assert.NotNull(released);
                await control.UpdateOneAsync(identity, Builders<BsonDocument>.Update
                    .Set("admissionOpen", false).Set("sourceSnapshotFrozen", false), cancellationToken: ct);
            }
        }

        await using IAsyncDisposable? admitted = await fence.CloseAndTryEnterAsync(ct);
        Assert.NotNull(admitted);
        Assert.Null(await realMutex.TryAcquireAsync(ct));
        output.WriteLine("APF_OFFLINE_MONGO source writer strict state and locked epoch recheck passed (fixture only)");
    }

    [OfflinePackIntegrationFact]
    public async Task EvictionDetachesOnlyExactRevisionAndRetainsDurableReplayProof()
    {
        using CancellationTokenSource timeout = new(TimeSpan.FromSeconds(90));
        CancellationToken ct = timeout.Token;
        IMongoDatabase db = CreateFixtureDatabase();
        OfflinePackPublicationRepository publications = new(db);
        IOfflinePackEvictionStore eviction = publications;
        OfflinePackStorageBudget budget = new(db);
        OfflinePackGenerationLock mutex = new(db);
        OfflinePackCleanupInventory inventory = new(db);
        OfflinePackPublication first = Publication(1);
        OfflinePackPublication second = Publication(2);
        foreach (OfflinePackObjectReference item in new[] { first.Catalog, first.Envelope })
        {
            Assert.True(await budget.TryReserveAsync(item.Sha256, item.Length, ct));
        }
        Assert.True(await publications.TryCommitAsync(first, ct));
        Assert.True(await publications.TryCommitAsync(second, ct));
        // No production serving exists in the isolated database. The test owns the
        // generation mutex, and uses the explicit fixture-only reader exclusion.
        await using (IAsyncDisposable? handle = await mutex.TryAcquireAsync(ct))
        {
            Assert.NotNull(handle);
            Assert.False(await eviction.TryDetachAsync(new(first.Request, first.Envelope.Sha256, 200, 2), ct));
            Assert.False(await eviction.TryDetachAsync(new(second.Request, new string('f', 64), 200, 2), ct));
            Mock<IOfflinePackMaintenanceFence> unavailable = new(MockBehavior.Strict);
            unavailable.Setup(x => x.TryEnterAsync(It.IsAny<CancellationToken>()))
                .ReturnsAsync((IAsyncDisposable?)null);
            Mock<IOfflinePackEvictionPermissionReader> policy = new(MockBehavior.Strict);
            OfflinePackEvictionService blocked = new(unavailable.Object, mutex, inventory, policy.Object, eviction);
            Assert.False(await blocked.TryDetachOneAsync(ct));
            Assert.NotNull(await publications.ReadCurrentAsync(second.Request.ParkId, "fr", "essential", ct));
        }
        Mock<IOfflinePackMaintenanceFence> fixtureFence = new(MockBehavior.Strict);
        Mock<IAsyncDisposable> fixtureHandle = new();
        fixtureHandle.Setup(x => x.DisposeAsync()).Returns(ValueTask.CompletedTask);
        fixtureFence.Setup(x => x.TryEnterAsync(It.IsAny<CancellationToken>())).ReturnsAsync(fixtureHandle.Object);
        Mock<IOfflinePackEvictionPermissionReader> permitted = new(MockBehavior.Strict);
        permitted.Setup(x => x.ReadPermittedAsync(It.IsAny<CancellationToken>()))
            .ReturnsAsync(new HashSet<OfflinePackBuildRequest> { second.Request });
        OfflinePackEvictionService service = new(fixtureFence.Object, mutex, inventory, permitted.Object, eviction);
        Assert.True(await service.TryDetachOneAsync(ct));
        Assert.False(await service.TryDetachOneAsync(ct));
        OfflinePackPublicationRepository restarted = new(db);
        Assert.Null(await restarted.ReadCurrentAsync(second.Request.ParkId, "fr", "essential", ct));
        Assert.True(await restarted.IsCommittedAsync(first.Request, ct));
        Assert.True(await restarted.IsCommittedAsync(second.Request, ct));
        Assert.False(await restarted.IsCommittedAsync(second.Request with { RevisionSequence = 99 }, ct));
        Assert.Empty(await inventory.ReadPublicationsAsync(ct));
        IReadOnlyList<OfflinePackStorageReservation> reservations = await inventory.ReadReservationsAsync(ct);
        Assert.Equal(2, reservations.Count); // detach has not released any byte or reservation
        Assert.Equal(2, OfflinePackCleanupPlanner.Plan(await inventory.ReadPublicationsAsync(ct), reservations).Count);
        Assert.False(await restarted.TryCommitAsync(second, ct));
        Assert.False(await restarted.TryCommitAsync(Publication(3) with
        { Request = second.Request with { RevisionSequence = 3 } }, ct));
        Assert.True(await restarted.TryCommitAsync(Publication(3), ct));
        Assert.True(await restarted.IsCommittedAsync(second.Request, ct));
        Assert.Empty(OfflinePackCleanupPlanner.Plan(await inventory.ReadPublicationsAsync(ct), reservations));
        Assert.False(await service.TryDetachOneAsync(ct)); // stale policy cannot detach new current
        output.WriteLine("APF_OFFLINE_MONGO exact detach, durable replay, no reservation release and monotone regeneration passed (fixture only)");
    }

    [OfflinePackIntegrationFact]
    public async Task DemandApprovalPreservesHighWaterAfterDetachAndRejectsReusedIdentities()
    {
        using CancellationTokenSource timeout = new(TimeSpan.FromSeconds(90));
        CancellationToken ct = timeout.Token;
        IMongoDatabase db = CreateFixtureDatabase();
        IMongoDatabase approvalDb = CreateFixtureDatabase();
        OfflinePackPublicationRepository publications = new(db);
        IOfflinePackEvictionStore eviction = publications;
        OfflinePackPublication first = Publication(1);
        OfflinePackPublication second = Publication(2);
        Assert.True(await publications.TryCommitAsync(first, ct));
        Assert.True(await publications.TryCommitAsync(second, ct));
        using Stream templateStream = typeof(OfflinePackIntegrationTests).Assembly
            .GetManifestResourceStream("Apf.OfflinePacks.SyntheticManifest")!;
        PackManifestV1 template = JsonSerializer.Deserialize<PackManifestV1>(templateStream)!;
        IMongoCollection<BsonDocument> approvals = approvalDb.GetCollection<BsonDocument>("offlinePackApprovals");
        IMongoCollection<BsonDocument> pointers = db.GetCollection<BsonDocument>("offlinePackPublications");
        FilterDefinition<BsonDocument> scopeFilter = Builders<BsonDocument>.Filter.Eq("_id", "v1:fixture-park:fr:essential");
        OfflinePackProjectionApprovalReader reader = new(approvalDb, db,
            new OfflinePackFixtureClock(new DateTimeOffset(2026, 12, 8, 0, 0, 0, TimeSpan.Zero)), "0.2.0", clockTrusted: true);
        OfflinePackDemandRequest scope = new("fixture-park", "fr", "essential");
        await ApproveAsync(Request(3));
        Assert.Equal(Request(3), await reader.ReadNextApprovedRequestAsync(scope, ct));
        Assert.Equal(2L, (await reader.ReadAsync(Request(3), ct))!.ValidationContext.LastAcceptedSequence);
        await ApproveAsync(Request(3) with { RevisionId = first.Request.RevisionId });
        Assert.Null(await reader.ReadNextApprovedRequestAsync(scope, ct));

        // Isolated fixture: no serving path, generation mutex held for metadata detach.
        await using (IAsyncDisposable? handle = await new OfflinePackGenerationLock(db).TryAcquireAsync(ct))
        {
            Assert.NotNull(handle);
            Assert.True(await eviction.TryDetachAsync(new(second.Request, second.Envelope.Sha256, 200, 2), ct));
        }
        await ApproveAsync(second.Request);
        Assert.Null(await reader.ReadNextApprovedRequestAsync(scope, ct));
        Assert.Null(await reader.ReadAsync(second.Request, ct));
        Assert.Null(await reader.ReadForCurrentAsync(second, ct));
        await ApproveAsync(Request(3) with { RevisionId = first.Request.RevisionId });
        Assert.Null(await reader.ReadNextApprovedRequestAsync(scope, ct));
        await ApproveAsync(Request(3));
        Assert.Equal(Request(3), await reader.ReadNextApprovedRequestAsync(scope, ct));
        Assert.Equal(2L, (await reader.ReadAsync(Request(3), ct))!.ValidationContext.LastAcceptedSequence);

        // A malformed ledger cannot reset high-water or become a fresh scope.
        BsonDocument detached = await pointers.Find(scopeFilter).SingleAsync(ct);
        await pointers.UpdateOneAsync(scopeFilter, Builders<BsonDocument>.Update.Set("detached.sequence", 1L), cancellationToken: ct);
        Assert.Null(await reader.ReadNextApprovedRequestAsync(scope, ct));
        await pointers.ReplaceOneAsync(scopeFilter, detached, cancellationToken: ct);
        Assert.True(await publications.TryCommitAsync(Publication(3), ct));
        Assert.Null(await reader.ReadNextApprovedRequestAsync(scope, ct));
        await ApproveAsync(Request(4));
        Assert.Equal(4L, (await reader.ReadNextApprovedRequestAsync(scope, ct))!.RevisionSequence);
        Assert.Equal(3L, (await reader.ReadAsync(Request(4), ct))!.ValidationContext.LastAcceptedSequence);
        output.WriteLine("APF_OFFLINE_MONGO approved demand preserves detached high-water and rejects reused identities (fixture only)");

        async Task ApproveAsync(OfflinePackBuildRequest request)
        {
            PackManifestV1 manifest = template with { RevisionId = request.RevisionId, RevisionSequence = request.RevisionSequence };
            await approvals.ReplaceOneAsync(scopeFilter, new BsonDocument
            {
                { "_id", "v1:fixture-park:fr:essential" }, { "approved", true },
                { "revisionId", request.RevisionId }, { "revisionSequence", request.RevisionSequence },
                { "projectionSha256", new string('1', 64) }, { "rightId", manifest.Rights[0].Id },
                { "manifestTemplateJson", JsonSerializer.Serialize(manifest) }, { "revokedRevisionIds", new BsonArray() }
            }, new ReplaceOptions { IsUpsert = true }, ct);
        }
    }

    [OfflinePackIntegrationFact]
    public async Task EvictionInventorySkipsHistoryFullScopeWithoutDiscardingItsReplayProof()
    {
        using CancellationTokenSource timeout = new(TimeSpan.FromSeconds(90));
        CancellationToken ct = timeout.Token;
        IMongoDatabase db = CreateFixtureDatabase();
        OfflinePackPublicationRepository publications = new(db);
        OfflinePackCleanupInventory inventory = new(db);
        int maximum = OfflinePackPublicationTransition.MaximumRetiredRevisions;
        OfflinePackPublication full = Publication(maximum + 1);
        OfflinePackPublication eligible = Publication(1) with
        {
            Request = Request(1) with { ParkId = "fixture-other" },
            Catalog = Object('a'), Envelope = Object('c')
        };
        // Add an exclusive chunk so the saturated scope would win without the fix.
        full = full with { AdditionalChunks = new[] { new OfflinePackPublishedChunk("items.json.gz", Object('d')) } };
        Assert.True(await publications.TryCommitAsync(full, ct));
        Assert.True(await publications.TryCommitAsync(eligible, ct));
        IMongoCollection<BsonDocument> collection = db.GetCollection<BsonDocument>("offlinePackPublications");
        FilterDefinition<BsonDocument> exact = Builders<BsonDocument>.Filter.Eq("_id", "v1:fixture-park:fr:essential");
        BsonArray history = new(Enumerable.Range(1, maximum).Select(i =>
            new BsonDocument { { "revisionId", $"r{i}" }, { "sequence", (long)i }, { "wasApproved", true } }));
        Assert.Equal(1L, (await collection.UpdateOneAsync(exact, Builders<BsonDocument>.Update.Set("retired", history),
            cancellationToken: ct)).ModifiedCount);
        OfflinePackStorageBudget budget = new(db);
        foreach (char key in "abcd")
        {
            OfflinePackObjectReference item = Object(key);
            Assert.True(await budget.TryReserveAsync(item.Sha256, item.Length, ct));
        }
        OfflinePackEvictionInventorySnapshot snapshot = await inventory.ReadEvictionInventoryAsync(ct);
        Assert.Equal(full.Request, Assert.Single(snapshot.FullHistory));
        Assert.Equal(2, snapshot.Publications.Count);
        Assert.All(snapshot.Publications, x => Assert.Empty(x.Retired));
        IReadOnlyList<OfflinePackStorageReservation> reservations = await inventory.ReadReservationsAsync(ct);
        Assert.Empty(OfflinePackCleanupPlanner.Plan(snapshot.Publications, reservations));
        OfflinePackEvictionCandidate candidate = Assert.IsType<OfflinePackEvictionCandidate>(
            OfflinePackEvictionPlanner.Select(snapshot.Publications, reservations,
                new HashSet<OfflinePackBuildRequest> { full.Request, eligible.Request }, snapshot.FullHistory));
        Assert.Equal(eligible.Request, candidate.Request);
        Assert.Equal(100L, candidate.ReclaimableBytes);
        Assert.True(await publications.IsCommittedAsync(Request(1), ct));
        Assert.Equal(maximum, (await collection.Find(exact).SingleAsync(ct))["retired"].AsBsonArray.Count);
    }

    [OfflinePackIntegrationFact]
    public async Task MongoSerializesWritersAndReservationsAndRetiresPreviousIdentity()
    {
        using CancellationTokenSource timeout = new CancellationTokenSource(TimeSpan.FromSeconds(90));
        CancellationToken ct = timeout.Token;
        IMongoDatabase db = CreateFixtureDatabase();
        OfflinePackGenerationLock mutex = new OfflinePackGenerationLock(db);
        OfflinePackGenerationLock other = new OfflinePackGenerationLock(db);
        await using (IAsyncDisposable? first = await mutex.TryAcquireAsync(ct))
        {
            Assert.NotNull(first);
            Assert.Null(await other.TryAcquireAsync(ct));
        }
        await using (IAsyncDisposable? next = await other.TryAcquireAsync(ct))
        {
            Assert.NotNull(next);
        }

        OfflinePackAdmissionLedger ledger = new OfflinePackAdmissionLedger(db);
        OfflinePackBuildRequest[] requests = Enumerable.Range(1, 36).Select(i => Request(i)).ToArray();
        List<bool> outcomes = new List<bool>();
        foreach (OfflinePackBuildRequest[] batch in requests.Chunk(6))
        {
            outcomes.AddRange(await Task.WhenAll(batch.Select(r => ledger.TryReserveAsync(r, ct))));
        }
        Assert.Equal(OfflinePackAdmissionLedger.MaximumPilotReservations, outcomes.Count(x => x));
        Assert.True(await ledger.TryReserveAsync(requests[0], ct));
        Assert.False(await ledger.TryReserveAsync(Request(100), ct));

        OfflinePackStorageBudget budget = new OfflinePackStorageBudget(db);
        // Seed an internally consistent near-cap ledger in this isolated test only.
        const int max = OfflinePackStorageLimits.MaximumObjects;
        const int size = OfflinePackStorageLimits.MaximumObjectBytes;
        BsonDocument objects = new BsonDocument(Enumerable.Range(1, max - 1).Select(i =>
            new BsonElement(i.ToString("x64"), new BsonInt64(size))));
        await db.GetCollection<BsonDocument>("offlinePackStorageBudget").InsertOneAsync(new BsonDocument
        {
            { "_id", "storage-v1" }, { "objects", objects }, { "count", max - 1 },
            { "bytes", (long)(max - 1) * size }
        }, cancellationToken: ct);
        string[] candidates = new[] { new string('a',64), new string('b',64) };
        bool[] accepted = await Task.WhenAll(candidates.Select(h => budget.TryReserveAsync(h, size, ct)));
        Assert.Single(accepted, x => x);
        Assert.True(await budget.TryReserveAsync(candidates[Array.IndexOf(accepted,true)], size, ct));
        Assert.False(await budget.TryReserveAsync(new string('c',64), 1, ct));

        OfflinePackPublicationRepository publications = new OfflinePackPublicationRepository(db);
        OfflinePackPublication revision1 = Publication(1);
        Assert.True(await publications.TryCommitAsync(revision1, ct));
        Assert.True(await publications.TryCommitAsync(Publication(2), ct));
        Assert.False(await publications.TryCommitAsync(revision1, ct));
        bool[] competing = await Task.WhenAll(publications.TryCommitAsync(Publication(3), ct),
            publications.TryCommitAsync(Publication(4), ct));
        Assert.Contains(true, competing);
        BsonDocument pointer = await db.GetCollection<BsonDocument>("offlinePackPublications")
            .Find(Builders<BsonDocument>.Filter.Empty).SingleAsync(ct);
        Assert.InRange(pointer["current"]["sequence"].ToInt64(), 3L, 4L);
        Assert.True(pointer["previous"].IsBsonNull);
        Assert.True(await publications.IsCommittedAsync(revision1.Request, ct));
        Assert.True(await publications.IsCommittedAsync(Request(2), ct));
        Assert.False(await publications.IsCommittedAsync(revision1.Request with { RevisionSequence = 99 }, ct));
        // Only a committed exact identity can release a slot, and only while
        // the same generation mutex excludes admissions and generation.
        await using (IAsyncDisposable? reclaim = await mutex.TryAcquireAsync(ct))
        {
            Assert.NotNull(reclaim);
            Assert.False(await ledger.ReleaseCommittedAsync(Request(100), ct));
            Assert.True(await ledger.ReleaseCommittedAsync(revision1.Request, ct));
            Assert.True(await ledger.ReleaseCommittedAsync(revision1.Request, ct));
            Assert.False(await ledger.IsReservedAsync(revision1.Request, ct));
        }
        // Reservation 1 may or may not have won the parallel initial quota race.
        // Fill a known slot deterministically below in a fresh ledger test.
        Assert.False(await publications.TryCommitAsync(Publication(5) with
        { Request = Request(5) with { RevisionId = revision1.Request.RevisionId } }, ct));
        OfflinePackPublicationState decoded = OfflinePackPublicationRepository.Decode(pointer);
        Assert.Contains(decoded.Retired, x => x.RevisionSequence == 1 && x.WasApproved);
        Assert.All(pointer["retired"].AsBsonArray, x => Assert.Equal(3, x.AsBsonDocument.ElementCount));
        output.WriteLine("APF_OFFLINE_MONGO lock, quota, replay, CAS and metadata-only retired identities passed");
    }

    [OfflinePackIntegrationFact]
    public async Task CommittedReservationIsRecycledWithoutAllowingUncommittedRelease()
    {
        using CancellationTokenSource timeout = new(TimeSpan.FromSeconds(90));
        CancellationToken ct = timeout.Token;
        IMongoDatabase db = CreateFixtureDatabase();
        OfflinePackAdmissionLedger ledger = new(db);
        OfflinePackPublicationRepository publications = new(db);
        OfflinePackGenerationLock mutex = new(db);
        await using IAsyncDisposable? handle = await mutex.TryAcquireAsync(ct);
        Assert.NotNull(handle);
        for (int i = 1; i <= OfflinePackAdmissionLedger.MaximumPilotReservations; i++)
        {
            Assert.True(await ledger.TryReserveAsync(Request(i), ct));
        }
        Assert.False(await ledger.TryReserveAsync(Request(100), ct));
        Assert.False(await ledger.ReleaseCommittedAsync(Request(1), ct));
        Assert.True(await ledger.IsReservedAsync(Request(1), ct));
        Assert.True(await publications.TryCommitAsync(Publication(1), ct));
        Assert.True(await publications.TryCommitAsync(Publication(2), ct));
        Assert.True(await ledger.ReleaseCommittedAsync(Request(1), ct)); // retired exact identity
        Assert.True(await ledger.ReleaseCommittedAsync(Request(1), ct)); // idempotent
        Assert.False(await ledger.ReleaseCommittedAsync(Request(1) with { RevisionSequence = 99 }, ct));
        Assert.False(await ledger.IsReservedAsync(Request(1), ct));
        Assert.True(await ledger.TryReserveAsync(Request(100), ct));
        Assert.False(await ledger.TryReserveAsync(Request(101), ct));
        Assert.True(await ledger.ReleaseCommittedAsync(Request(2), ct)); // current exact identity
        Assert.True(await ledger.TryReserveAsync(Request(101), ct));
        Assert.False(await ledger.TryReserveAsync(Request(102), ct));
    }

    [OfflinePackIntegrationFact]
    public async Task TerminalRecoveryReleasesOnlyExactFinishedJobsAndKeepsMissingOrAmbiguousSlots()
    {
        using CancellationTokenSource timeout = new(TimeSpan.FromSeconds(90));
        CancellationToken ct = timeout.Token;
        IMongoDatabase db = CreateFixtureDatabase();
        MongoDbSettings settings = new() { DurableBackgroundJobsCollectionName = "fixturePackJobs" };
        OfflinePackAdmissionLedger ledger = new(db, settings);
        OfflinePackPublicationRepository publications = new(db);
        OfflinePackGenerationLock mutex = new(db);
        await using IAsyncDisposable? handle = await mutex.TryAcquireAsync(ct);
        Assert.NotNull(handle);
        for (int i = 1; i <= OfflinePackAdmissionLedger.MaximumPilotReservations; i++)
        {
            Assert.True(await ledger.TryReserveAsync(Request(i), ct));
        }
        IMongoCollection<DurableBackgroundJobDocument> jobs = db.GetCollection<DurableBackgroundJobDocument>(settings.DurableBackgroundJobsCollectionName);
        DurableBackgroundJobDocument Job(int i, DurableBackgroundJobStatus status) => new()
        {
            Kind = OfflinePackGenerationJobHandler.Kind, IdempotencyKey = Request(i).IdempotencyKey,
            PayloadVersion = 1, PayloadJson = JsonSerializer.Serialize(Request(i)), Status = status,
            CompletedAtUtc = DateTime.UtcNow
        };
        DurableBackgroundJobDocument leased = Job(3, DurableBackgroundJobStatus.DeadLetter);
        leased.LeaseToken = "fixture-token";
        DurableBackgroundJobDocument wrongPayload = Job(4, DurableBackgroundJobStatus.Cancelled);
        wrongPayload.PayloadJson = JsonSerializer.Serialize(Request(5));
        DurableBackgroundJobDocument incomplete = Job(8, DurableBackgroundJobStatus.Cancelled);
        incomplete.CompletedAtUtc = null;
        await jobs.InsertManyAsync(new[]
        {
            Job(1, DurableBackgroundJobStatus.DeadLetter), Job(2, DurableBackgroundJobStatus.Cancelled),
            leased, wrongPayload, Job(5, DurableBackgroundJobStatus.Pending),
            Job(6, DurableBackgroundJobStatus.Succeeded), Job(7, DurableBackgroundJobStatus.Succeeded), incomplete
        }, cancellationToken: ct);
        // Only job 7 has independent proof of a committed publication.
        Assert.True(await publications.TryCommitAsync(Publication(7), ct));
        Assert.False(await ledger.TryReserveAsync(Request(100), ct));
        Assert.Equal(3, await ledger.ReconcileTerminalAsync(ct));
        Assert.Equal(0, await ledger.ReconcileTerminalAsync(ct));
        foreach (int i in new[] { 1, 2, 7 })
        {
            Assert.False(await ledger.IsReservedAsync(Request(i), ct));
        }
        foreach (int i in new[] { 3, 4, 5, 6, 8, 9 })
        {
            Assert.True(await ledger.IsReservedAsync(Request(i), ct));
        }
        foreach (int i in new[] { 100, 101, 102 })
        {
            Assert.True(await ledger.TryReserveAsync(Request(i), ct));
        }
        Assert.False(await ledger.TryReserveAsync(Request(103), ct));
        // A deleted job is not proof of terminal completion.
        await jobs.DeleteManyAsync(Builders<DurableBackgroundJobDocument>.Filter.Empty, ct);
        Assert.Equal(0, await ledger.ReconcileTerminalAsync(ct));
        Assert.False(await ledger.TryReserveAsync(Request(104), ct));
    }

    [OfflinePackIntegrationFact]
    public async Task ReservationJournalsExactRequestAndConfirmsOnlyDurableMatchingJob()
    {
        using CancellationTokenSource timeout = new(TimeSpan.FromSeconds(90));
        CancellationToken ct = timeout.Token;
        IMongoDatabase db = CreateFixtureDatabase();
        MongoDbSettings settings = new() { DurableBackgroundJobsCollectionName = "fixturePackJobs" };
        OfflinePackAdmissionLedger ledger = new(db, settings);
        OfflinePackGenerationLock mutex = new(db);
        await using IAsyncDisposable? handle = await mutex.TryAcquireAsync(ct);
        Assert.NotNull(handle);
        OfflinePackBuildRequest request = Request(1);
        Assert.True(await ledger.TryReserveAsync(request, ct));
        Assert.True(await ledger.TryReserveAsync(request, ct));
        OfflinePackAdmissionLedger reopened = new(db, settings);
        Assert.Equal(request, Assert.Single(await reopened.ReadUnconfirmedAsync(ct)));
        Assert.False(await reopened.ConfirmEnqueuedAsync(request, ct));
        IMongoCollection<DurableBackgroundJobDocument> jobs = db.GetCollection<DurableBackgroundJobDocument>(settings.DurableBackgroundJobsCollectionName);
        DurableBackgroundJobDocument job = new()
        {
            Kind = OfflinePackGenerationJobHandler.Kind, IdempotencyKey = request.IdempotencyKey, PayloadVersion = 1,
            PayloadJson = JsonSerializer.Serialize(Request(2)), Status = DurableBackgroundJobStatus.Pending
        };
        await jobs.InsertOneAsync(job, cancellationToken: ct);
        Assert.False(await reopened.ConfirmEnqueuedAsync(request, ct));
        await jobs.UpdateOneAsync(x => x.Id == job.Id, Builders<DurableBackgroundJobDocument>.Update
            .Set(x => x.PayloadJson, JsonSerializer.Serialize(request)), cancellationToken: ct);
        Assert.True(await reopened.ConfirmEnqueuedAsync(request, ct));
        Assert.True(await reopened.ConfirmEnqueuedAsync(request, ct));
        Assert.Empty(await reopened.ReadUnconfirmedAsync(ct));
        Assert.True(await reopened.IsReservedAsync(request, ct));
        // A confirmed job disappearing does not recreate an unconfirmed entry.
        await jobs.DeleteOneAsync(x => x.Id == job.Id, ct);
        Assert.True(await reopened.TryReserveAsync(request, ct));
        Assert.Empty(await reopened.ReadUnconfirmedAsync(ct));
        // A legacy hash-only reservation also remains unknown.
        await db.GetCollection<BsonDocument>("offlinePackAdmission").UpdateOneAsync(
            Builders<BsonDocument>.Filter.Eq("_id", "pilot-v1"), Builders<BsonDocument>.Update
                .AddToSet("keys", Request(2).IdempotencyKey).Inc("count", 1), cancellationToken: ct);
        Assert.True(await reopened.TryReserveAsync(Request(2), ct));
        Assert.Empty(await reopened.ReadUnconfirmedAsync(ct));
        Assert.True(await reopened.TryReserveAsync(Request(3), ct));
        Assert.Equal(Request(3), Assert.Single(await reopened.ReadUnconfirmedAsync(ct)));
        Assert.True(await new OfflinePackPublicationRepository(db).TryCommitAsync(Publication(3), ct));
        Assert.True(await reopened.ReleaseCommittedAsync(Request(3), ct));
        Assert.Empty(await reopened.ReadUnconfirmedAsync(ct));
    }

    [OfflinePackIntegrationFact]
    public async Task CleanupInventoryReadsAllPagesAndRejectsLateMalformedOrOversizedState()
    {
        using CancellationTokenSource timeout = new(TimeSpan.FromSeconds(90));
        CancellationToken ct = timeout.Token;
        IMongoDatabase db = CreateFixtureDatabase();
        OfflinePackGenerationLock mutex = new(db);
        await using IAsyncDisposable? handle = await mutex.TryAcquireAsync(ct);
        Assert.NotNull(handle);
        OfflinePackPublicationRepository publications = new(db);
        for (int i = 1; i <= 40; i++)
        {
            OfflinePackPublication first = Publication(1);
            first = first with { Request = first.Request with { ParkId = $"fixture-park-{i:D3}" } };
            Assert.True(await publications.TryCommitAsync(first, ct));
            OfflinePackPublication next = Publication(2);
            next = next with { Request = next.Request with { ParkId = first.Request.ParkId },
                Envelope = Object(i == 40 ? 'c' : 'b') };
            Assert.True(await publications.TryCommitAsync(next, ct));
        }
        OfflinePackCleanupInventory inventory = new(db);
        IReadOnlyList<OfflinePackPublicationState> states = await inventory.ReadPublicationsAsync(ct);
        Assert.Equal(40, states.Count);
        Assert.All(states, x => Assert.Empty(x.Retired));
        Assert.Equal("fixture-park-040", states[^1].Current.Request.ParkId);
        OfflinePackStorageReservation[] reservations = new[] { 'a', 'b', 'c', 'd' }
            .Select(c => new OfflinePackStorageReservation(new string(c, 64), 100)).ToArray();
        Assert.Equal(new string('d', 64), Assert.Single(OfflinePackCleanupPlanner.Plan(states, reservations)).Sha256);

        IMongoCollection<BsonDocument> pointers = db.GetCollection<BsonDocument>("offlinePackPublications");
        FilterDefinition<BsonDocument> late = Builders<BsonDocument>.Filter.Eq("_id", "v1:fixture-park-040:fr:essential");
        BsonDocument valid = await pointers.Find(late).SingleAsync(ct);
        Assert.Single(valid["retired"].AsBsonArray); // metadata remains on disk
        await pointers.UpdateOneAsync(late, Builders<BsonDocument>.Update.Set("retired",
            new BsonArray { new BsonDocument { { "revisionId", "r2" }, { "sequence", 1L }, { "wasApproved", true } } }),
            cancellationToken: ct);
        await Assert.ThrowsAsync<FormatException>(() => inventory.ReadPublicationsAsync(ct));
        await pointers.ReplaceOneAsync(late, valid, cancellationToken: ct);

        BsonDocument mismatched = valid.DeepClone().AsBsonDocument;
        mismatched["_id"] = "v1:wrong-scope:fr:essential";
        await pointers.InsertOneAsync(mismatched, cancellationToken: ct);
        await Assert.ThrowsAsync<FormatException>(() => inventory.ReadPublicationsAsync(ct));
        await pointers.DeleteOneAsync(Builders<BsonDocument>.Filter.Eq("_id", mismatched["_id"]), ct);

        BsonDocument[] extra = Enumerable.Range(41, OfflinePackCleanupPlanner.MaximumScopes + 1 - 40).Select(i =>
        {
            BsonDocument value = valid.DeepClone().AsBsonDocument;
            string park = $"fixture-park-{i:D3}";
            value["_id"] = $"v1:{park}:fr:essential";
            value["current"]["parkId"] = park;
            return value;
        }).ToArray();
        await pointers.InsertManyAsync(extra, cancellationToken: ct);
        await Assert.ThrowsAsync<FormatException>(() => inventory.ReadPublicationsAsync(ct));
    }

    [OfflinePackIntegrationFact]
    public async Task CurrentPublicationReadIsExactAndNeverFallsBackToPreviousOrUnboundPointer()
    {
        using CancellationTokenSource timeout = new CancellationTokenSource(TimeSpan.FromSeconds(90));
        CancellationToken ct = timeout.Token;
        IMongoDatabase db = CreateFixtureDatabase();
        OfflinePackPublicationRepository writer = new OfflinePackPublicationRepository(db);
        IOfflinePackCurrentPublicationReader reader = writer;
        Assert.Null(await reader.ReadCurrentAsync("fixture-park", "fr", "essential", ct));
        Assert.Null(await reader.ReadCurrentAsync("fixture:park", "fr", "essential", ct));
        Assert.True(await writer.TryCommitAsync(Publication(1), ct));
        Assert.True(await writer.TryCommitAsync(Publication(2), ct));
        OfflinePackPublication current = Assert.IsType<OfflinePackPublication>(
            await reader.ReadCurrentAsync("fixture-park", "fr", "essential", ct));
        Assert.Equal(Request(2), current.Request);
        Assert.Equal(Publication(2).ApprovalStamp, current.ApprovalStamp);
        Assert.Null(await reader.ReadCurrentAsync("fixture-park", "en", "essential", ct));
        Assert.Null(await reader.ReadCurrentAsync("fixture-park", "fr", "complete", ct));
        Assert.Null(await reader.ReadCurrentAsync("other-park", "fr", "essential", ct));
        IMongoCollection<BsonDocument> collection = db.GetCollection<BsonDocument>("offlinePackPublications");
        FilterDefinition<BsonDocument> scope = Builders<BsonDocument>.Filter.Eq("_id", "v1:fixture-park:fr:essential");

        await collection.UpdateOneAsync(scope, Builders<BsonDocument>.Update.Unset("current.approvalStamp"), cancellationToken: ct);
        Assert.Null(await reader.ReadCurrentAsync("fixture-park", "fr", "essential", ct));
        await collection.UpdateOneAsync(scope, Builders<BsonDocument>.Update.Set("current.approvalStamp", Publication(2).ApprovalStamp)
            .Set("current.parkId", "other-park"), cancellationToken: ct);
        Assert.Null(await reader.ReadCurrentAsync("fixture-park", "fr", "essential", ct));
        await collection.UpdateOneAsync(scope, Builders<BsonDocument>.Update.Set("current.parkId", "fixture-park")
            .Set("current.envelope.length", "invalid"), cancellationToken: ct);
        Assert.Null(await reader.ReadCurrentAsync("fixture-park", "fr", "essential", ct));
        // No previous payload remains referenced or becomes an implicit fallback.
        BsonDocument document = await collection.Find(scope).SingleAsync(ct);
        Assert.True(document["previous"].IsBsonNull);
        Assert.Equal(1L, document["retired"].AsBsonArray.Single()["sequence"].ToInt64());
    }

    [OfflinePackIntegrationFact]
    public async Task MinioStoresAndVerifiesExactBytesWithDeduplication()
    {
        using CancellationTokenSource timeout = new CancellationTokenSource(TimeSpan.FromSeconds(90));
        CancellationToken ct = timeout.Token;
        IMongoDatabase db = CreateFixtureDatabase();
        int port = FixturePort("APF_OFFLINE_FIXTURE_MINIO_PORT");
        IMinioClient client = new MinioClient().WithEndpoint("127.0.0.1", port)
            .WithCredentials("apf-fixture", Environment.GetEnvironmentVariable("APF_OFFLINE_FIXTURE_MINIO_PASSWORD")
                ?? throw new InvalidOperationException("Missing fixture credential")).WithSSL(false).Build();
        const string bucket = "apf-offline-fixture";
        await client.MakeBucketAsync(new MakeBucketArgs().WithBucket(bucket), ct);
        MinioOfflinePackObjectStore store = new MinioOfflinePackObjectStore(client, bucket, "fixture-images", new OfflinePackStorageBudget(db));
        byte[] bytes = "synthetic offline object"u8.ToArray();
        Stopwatch stopwatch = Stopwatch.StartNew();
        OfflinePackObjectReference first = await store.PutVerifiedAsync(bytes, "application/json", ct);
        OfflinePackObjectReference second = await store.PutVerifiedAsync(bytes, "application/json", ct);
        Assert.Equal(first, second);
        Assert.Equal(Convert.ToHexString(SHA256.HashData(bytes)).ToLowerInvariant(), first.Sha256);
        Assert.Equal(bytes.LongLength, first.Length);
        // Inject corruption into the disposable fixture, never into production objects.
        byte[] invalid = bytes.ToArray();
        invalid[0] ^= 1;
        using MemoryStream corrupted = new MemoryStream(invalid);
        await client.PutObjectAsync(new PutObjectArgs().WithBucket(bucket).WithObject(first.Key)
            .WithStreamData(corrupted).WithObjectSize(invalid.LongLength).WithContentType("application/json"), ct);
        await Assert.ThrowsAsync<FormatException>(() => store.PutVerifiedAsync(bytes, "application/json", ct));
        output.WriteLine($"APF_OFFLINE_MINIO exact bytes/dedup/corruption passed; synthetic elapsed_ms={stopwatch.ElapsedMilliseconds}");
    }

    [OfflinePackIntegrationFact]
    public Task FullSignedPackFromMongoThroughMinioAndGuardedCleanup() =>
        VerifySignedPackAsync(100);

    [OfflinePackIntegrationFact]
    public Task LargeSyntheticPackFromMongoThroughMinioAndGuardedCleanup() =>
        VerifySignedPackAsync(900);

    [OfflinePackIntegrationFact]
    public Task CompletePackFromScopedSourceMediaThroughSignedPublication() =>
        VerifySignedPackAsync(100, complete: true);

    private async Task VerifySignedPackAsync(int itemCount, bool complete = false)
    {
        using CancellationTokenSource timeout = new CancellationTokenSource(TimeSpan.FromSeconds(90));
        CancellationToken ct = timeout.Token;
        IMongoDatabase db = CreateFixtureDatabase();
        IMongoDatabase approvalsDb = db.Client.GetDatabase(db.DatabaseNamespace.DatabaseName + "_approvals");
        MongoDbSettings settings = new MongoDbSettings();
        IMongoCollection<ParkDocument> parks = db.GetCollection<ParkDocument>(settings.ParksCollectionName);
        IMongoCollection<ParkZoneDocument> zones = db.GetCollection<ParkZoneDocument>(settings.ParkZonesCollectionName);
        IMongoCollection<ParkItemDocument> items = db.GetCollection<ParkItemDocument>(settings.ParkItemsCollectionName);
        const string parkId = "fixture-park";
        await parks.InsertOneAsync(new ParkDocument
        {
            Id = parkId, Name = "Synthetic park", IsVisible = true, Status = ParkStatus.Operating,
            Latitude = 50.1, Longitude = 3.1, Descriptions = new() { new() { LanguageCode = "fr", Value = "NOT_IN_PACK" } }
        }, cancellationToken: ct);
        await zones.InsertManyAsync(new[]
        {
            new ParkZoneDocument { Id = "public-zone", ParkId = parkId, IsVisible = true,
                Names = new() { new() { LanguageCode = "fr", Value = "Zone visible" } } },
            new ParkZoneDocument { Id = "hidden-zone", ParkId = parkId, IsVisible = false,
                Names = new() { new() { LanguageCode = "fr", Value = "NOT_IN_PACK" } } }
        }, cancellationToken: ct);
        ParkItemDocument Ride(string id, bool visible, string status) => new()
        {
            Id = id, ParkId = parkId, ZoneId = "hidden-zone", Name = id, IsVisible = visible,
            Category = ParkItemCategory.Attraction, Type = ParkItemType.RollerCoaster,
            AttractionDetails = new() { Status = status, ExternalId = "NOT_IN_PACK" },
            AttractionLocations = new() { Entrance = new GeoPointDocument { Latitude = 50.12, Longitude = 3.12 } }
        };
        ParkItemDocument zeroRide = Ride("zero-ride", true, "Operating");
        zeroRide.Latitude = 0;
        zeroRide.Longitude = 0;
        zeroRide.AttractionLocations = new() { Entrance = new GeoPointDocument { Latitude = 0, Longitude = 0 } };
        IEnumerable<ParkItemDocument> rides = Enumerable.Range(1, itemCount).Select(n => Ride($"ride-{n:D3}", true, "Operating"))
            .Concat(new[] { Ride("hidden-ride", false, "Operating"), Ride("closed-ride", true, "ClosedDefinitively"), zeroRide });
        await items.InsertManyAsync(rides, cancellationToken: ct);
        string runtimeName = db.DatabaseNamespace.DatabaseName;
        string approvalName = approvalsDb.DatabaseNamespace.DatabaseName;
        string suffix = Guid.NewGuid().ToString("N");
        string runtimeUser = "e2e_runtime_" + suffix;
        string approvalUser = "e2e_approval_" + suffix;
        string runtimePassword = Convert.ToHexString(RandomNumberGenerator.GetBytes(24));
        string approvalPassword = Convert.ToHexString(RandomNumberGenerator.GetBytes(24));
        IMongoDatabase admin = db.Client.GetDatabase("admin");
        await CreateScopedUserAsync(runtimeUser, runtimePassword, runtimeName, "readWrite");
        await CreateScopedUserAsync(approvalUser, approvalPassword, approvalName, "read");
        IMongoDatabase runtimeDb = CreateFixtureMongoClient(runtimeUser, runtimePassword).GetDatabase(runtimeName);
        IMongoDatabase approvalReaderDb = CreateFixtureMongoClient(approvalUser, approvalPassword).GetDatabase(approvalName);
        OfflinePackCatalogReader catalog = new OfflinePackCatalogReader(runtimeDb, settings);
        OfflinePackCatalogProjection projection = Assert.IsType<OfflinePackCatalogProjection>(await catalog.ReadAsync(parkId, "fr", ct));
        Assert.Single(projection.Zones);
        Assert.Equal(itemCount + 1, projection.Items.Count);
        Assert.All(projection.Items, x => Assert.Null(x.ZoneId));
        Assert.DoesNotContain(projection.Points, x => x.EntityId == "hidden-ride" || x.EntityId == "closed-ride");
        // (0,0) is an absent coordinate: the item stays listed, no point is projected.
        Assert.Contains(projection.Items, x => x.Id == "zero-ride");
        Assert.DoesNotContain(projection.Points, x => x.EntityId == "zero-ride");
        Assert.Contains(projection.Points, x => x.EntityId == "ride-001" && x.Kind == "entrance" && x.LatitudeE6 == 50_120_000);
        Assert.Null(await catalog.ReadAsync(parkId, "en", ct));

        string tier = complete ? "complete" : "essential";
        const string imageBucket = "apf-offline-e2e-source";
        IOfflinePackMediaReader? mediaReader = null;
        IReadOnlyList<OfflinePackMediaAsset> media = Array.Empty<OfflinePackMediaAsset>();
        if (complete)
        {
            // Root is used only to provision this isolated CI fixture. Generation and
            // source reads below use the scoped identities, never the setup credential.
            IMinioClient setup = CreateScopedMinioClient("apf-fixture", "APF_OFFLINE_FIXTURE_MINIO_PASSWORD");
            string planKey = ParkOfficialMapStorageKeys.Build(parkId, "plan-complete", "v1", "pdf");
            await parks.UpdateOneAsync(x => x.Id == parkId, Builders<ParkDocument>.Update.Set(x => x.OfficialMaps,
                new List<ParkOfficialMapDocument>
                {
                    new() { Id = "plan-complete", Year = 2026, Format = ParkOfficialMapFormat.Pdf,
                        IsVisible = true, LanguageCode = "fr", ContentType = "application/pdf", StorageKey = planKey }
                }), cancellationToken: ct);
            IMongoCollection<ImageDocument> images = db.GetCollection<ImageDocument>(settings.ImagesCollectionName);
            await images.InsertManyAsync(new[]
            {
                new ImageDocument { Id = "complete-photo", Path = "fixture/complete-photo", OwnerType = ImageOwnerType.Park,
                    OwnerId = parkId, Category = ImageCategory.Park, IsPublished = true, IsCurrent = true,
                    Credits = new() { new() { LanguageCode = "fr", Value = "Synthetic complete credit" } } },
                new ImageDocument { Id = "complete-hidden", Path = "fixture/complete-hidden", OwnerType = ImageOwnerType.ParkItem,
                    OwnerId = "hidden-ride", Category = ImageCategory.ParkItem, IsPublished = true }
            }, cancellationToken: ct);
            byte[] png = Convert.FromBase64String("iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAQAAAC1HAwCAAAAC0lEQVR42mP8/x8AAwMCAO+jRZkAAAAASUVORK5CYII=");
            byte[] jpeg = Convert.FromBase64String("/9j/4AAQSkZJRgABAQAAAQABAAD/2wBDAAgGBgcGBQgHBwcJCQgKDBQNDAsLDBkSEw8UHRofHh0aHBwgJC4nICIsIxwcKDcpLDAxNDQ0Hyc5PTgyPC4zNDL/2wBDAQkJCQwLDBgNDRgyIRwhMjIyMjIyMjIyMjIyMjIyMjIyMjIyMjIyMjIyMjIyMjIyMjIyMjIyMjIyMjIyMjIyMjL/wAARCAABAAEDASIAAhEBAxEB/8QAHwAAAQUBAQEBAQEAAAAAAAAAAAECAwQFBgcICQoL/8QAtRAAAgEDAwIEAwUFBAQAAAF9AQIDAAQRBRIhMUEGE1FhByJxFDKBkaEII0KxwRVS0fAkM2JyggkKFhcYGRolJicoKSo0NTY3ODk6Q0RFRkdISUpTVFVWV1hZWmNkZWZnaGlqc3R1dnd4eXqDhIWGh4iJipKTlJWWl5iZmqKjpKWmp6ipqrKztLW2t7i5usLDxMXGx8jJytLT1NXW19jZ2uHi4+Tl5ufo6erx8vP09fb3+Pn6/8QAHwEAAwEBAQEBAQEBAQAAAAAAAAECAwQFBgcICQoL/8QAtREAAgECBAQDBAcFBAQAAQJ3AAECAxEEBSExBhJBUQdhcRMiMoEIFEKRobHBCSMzUvAVYnLRChYkNOEl8RcYGRomJygpKjU2Nzg5OkNERUZHSElKU1RVVldYWVpjZGVmZ2hpanN0dXZ3eHl6goOEhYaHiImKkpOUlZaXmJmaoqOkpaanqKmqsrO0tba3uLm6wsPExcbHyMnK0tPU1dbX2Nna4uPk5ebn6Onq8vP09fb3+Pn6/9oADAMBAAIRAxEAPwDi6KKK+ZP3E//Z");
            await PutSourceAsync("fixture/complete-photo.png", "image/png", png);
            await PutSourceAsync("fixture/complete-photo.w640.v2.jpg", "image/jpeg", jpeg);
            await PutSourceAsync("fixture/complete-hidden.png", "image/png", png);
            await PutSourceAsync(planKey, "application/pdf", "%PDF-1.4\n%%EOF"u8.ToArray());
            mediaReader = new MinioOfflinePackMediaReader(runtimeDb, settings,
                CreateScopedMinioClient("e2emedia", "APF_OFFLINE_FIXTURE_MEDIA_PASSWORD"),
                new MinioImageStorageSettings { Bucket = imageBucket });
            media = await mediaReader.ReadAsync(projection, "fr", ct);
            Assert.Equal(2, media.Count);
            OfflinePackMediaAsset photo = Assert.Single(media, x => x.Role == "image");
            Assert.Equal("images/park/complete-photo.jpg", photo.Path);
            Assert.Equal(jpeg, photo.Bytes);
            Assert.Equal("Synthetic complete credit", photo.Attribution);
            Assert.Equal("plans/plan-complete.pdf", Assert.Single(media, x => x.Role == "plan").Path);

            async Task PutSourceAsync(string path, string mime, byte[] bytes)
            {
                using MemoryStream stream = new MemoryStream(bytes, writable: false);
                await setup.PutObjectAsync(new PutObjectArgs().WithBucket(imageBucket).WithObject(path)
                    .WithStreamData(stream).WithObjectSize(bytes.Length).WithContentType(mime), ct);
            }
        }
        string projectionFingerprint = OfflinePackProjectionCodec.Fingerprint(projection, media);
        using Stream templateStream = typeof(OfflinePackIntegrationTests).Assembly
            .GetManifestResourceStream("Apf.OfflinePacks.SyntheticManifest")!;
        PackManifestV1 template = JsonSerializer.Deserialize<PackManifestV1>(templateStream)!;
        if (complete)
        {
            template = template with { Tier = tier, PublishedAtUtc = "2026-12-08T00:00:00Z" };
        }
        OfflinePackBuildRequest request = new OfflinePackBuildRequest(parkId, template.RevisionId, template.RevisionSequence, "fr", tier);
        DateTimeOffset now = new DateTimeOffset(2026, 12, 8, 0, 0, 0, TimeSpan.Zero);
        IMongoCollection<BsonDocument> approvalCollection = approvalsDb.GetCollection<BsonDocument>("offlinePackApprovals");
        await approvalCollection.InsertOneAsync(new BsonDocument
        {
            { "_id", $"v1:fixture-park:fr:{tier}" }, { "approved", true },
            { "revisionId", request.RevisionId }, { "revisionSequence", request.RevisionSequence },
            { "projectionSha256", projectionFingerprint },
            { "rightId", template.Rights[0].Id }, { "manifestTemplateJson", JsonSerializer.Serialize(template) },
            { "revokedRevisionIds", new BsonArray() }
        }, cancellationToken: ct);
        OfflinePackProjectionApprovalReader approvalReader = new OfflinePackProjectionApprovalReader(approvalReaderDb, runtimeDb,
            new OfflinePackFixtureClock(now), "0.2.0", clockTrusted: true);
        QualifiedOfflinePackSource source = new QualifiedOfflinePackSource(catalog, approvalReader, mediaReader);
        OfflinePackAdmissionLedger admission = new OfflinePackAdmissionLedger(runtimeDb);
        Assert.True(await admission.TryReserveAsync(request, ct));
        OfflinePackStorageBudget budget = new OfflinePackStorageBudget(runtimeDb);
        OfflinePackPublicationRepository publications = new OfflinePackPublicationRepository(runtimeDb);
        OfflinePackGenerationLock mutex = new OfflinePackGenerationLock(runtimeDb);
        IMinioClient minio = CreateScopedMinioClient("e2ewriter", "APF_OFFLINE_FIXTURE_WRITER_PASSWORD");
        IMinioClient readMinio = CreateScopedMinioClient("e2ereader", "APF_OFFLINE_FIXTURE_READER_PASSWORD");
        IMinioClient maintenanceMinio = CreateScopedMinioClient("e2emaintenance", "APF_OFFLINE_FIXTURE_MAINTENANCE_PASSWORD");
        string bucket = complete ? "apf-offline-e2e-complete" : $"apf-offline-e2e-{itemCount}";
        MinioOfflinePackObjectStore store = new MinioOfflinePackObjectStore(minio, bucket, imageBucket, budget);
        string directory = Directory.CreateTempSubdirectory("apf-offline-e2e-").FullName;
        try
        {
            using ECDsa key = ECDsa.Create(ECCurve.NamedCurves.nistP256);
            string keyPath = Path.Combine(directory, "fixture.der");
            string trustPath = Path.Combine(directory, "trust.json");
            byte[] secret = key.ExportPkcs8PrivateKey();
            try { await File.WriteAllBytesAsync(keyPath, secret, ct); }
            finally { CryptographicOperations.ZeroMemory(secret); }
            await File.WriteAllTextAsync(trustPath, JsonSerializer.Serialize(new
            {
                ValidUntilUtc = now.AddDays(1),
                Keys = new[] { new { Id = "fixture-key", SpkiBase64Url = PackContractReader.EncodeBase64Url(key.ExportSubjectPublicKeyInfo()),
                    NotBeforeUtc = now.AddDays(-1), NotAfterUtc = now.AddDays(1) } },
                Revoked = Array.Empty<string>()
            }), ct);
            PinnedOfflinePackTrustProvider trust = new PinnedOfflinePackTrustProvider(trustPath);
            OfflinePackGenerationJobHandler handler = new OfflinePackGenerationJobHandler(new(true), source, new OfflinePackBuilder(),
                new FileOfflinePackSigner("fixture-key", keyPath), trust, store, publications, admission, mutex);
            using Process process = Process.GetCurrentProcess();
            TimeSpan cpuBefore = process.TotalProcessorTime;
            Stopwatch elapsed = Stopwatch.StartNew();
            DurableBackgroundJobExecutionContext context = new DurableBackgroundJobExecutionContext("fixture-job", 1, JsonSerializer.SerializeToElement(request), null, 1, null);
            DurableBackgroundJobHandlerResult result = await handler.HandleAsync(context, ct);
            elapsed.Stop();
            process.Refresh();
            output.WriteLine($"APF_OFFLINE_E2E tier={tier} synthetic_items={itemCount} elapsed_ms={elapsed.ElapsedMilliseconds} test_process_cpu_ms={(process.TotalProcessorTime - cpuBefore).TotalMilliseconds:F0} test_process_peak_working_set_bytes={process.PeakWorkingSet64} (not isolated pack RAM or VPS measurements)");
            Assert.Equal(DurableBackgroundJobHandlerOutcome.Succeeded, result.Outcome);
            Assert.True(await publications.IsCommittedAsync(request, ct));
            Assert.False(await admission.IsReservedAsync(request, ct));
            OfflinePackPublicationState pointer = OfflinePackPublicationRepository.Decode(await runtimeDb.GetCollection<BsonDocument>("offlinePackPublications")
                .Find(Builders<BsonDocument>.Filter.Empty).SingleAsync(ct));
            Assert.Equal(projectionFingerprint, pointer.Current.ProjectionSha256);
            Assert.True(OfflinePackPublicationTransition.HasApprovalBinding(pointer.Current));
            Assert.Null(await approvalReader.ReadAsync(request, ct)); // generation gate remains monotone
            Assert.NotNull(await approvalReader.ReadForCurrentAsync(pointer.Current, ct));
            Assert.Null(await approvalReader.ReadForCurrentAsync(pointer.Current with { ApprovalStamp = new string('f', 64) }, ct));
            await approvalCollection.UpdateOneAsync(Builders<BsonDocument>.Filter.Empty,
                Builders<BsonDocument>.Update.Set("approved", false), cancellationToken: ct);
            Assert.Null(await approvalReader.ReadForCurrentAsync(pointer.Current, ct));
            await approvalCollection.UpdateOneAsync(Builders<BsonDocument>.Filter.Empty,
                Builders<BsonDocument>.Update.Set("approved", true), cancellationToken: ct);
            Assert.Equal(3 + media.Count, pointer.Current.AdditionalChunks.Count);
            byte[] envelope = await ReadObject(pointer.Current.Envelope.Key);
            using Stream schemaStream = typeof(OfflinePackBuilder).Assembly.GetManifestResourceStream("Apf.OfflinePacks.manifest-v1.schema.json")!;
            using JsonDocument schema = JsonDocument.Parse(schemaStream);
            PackValidationContext validation = new PackValidationContext(parkId, "fr", tier, "android", "0.2.0", now, true,
                new HashSet<string> { "catalog" }, 0, new HashSet<string>());
            PackTrustSnapshot snapshot = await trust.GetAsync(ct);
            PackManifestV1 manifest = PackContractReader.Read(envelope, snapshot, schema.RootElement, validation);
            Assert.Equal(4 + media.Count, manifest.Chunks.Count);
            foreach (PackManifestV1ChunksItem chunk in manifest.Chunks)
            {
                OfflinePackObjectReference reference = chunk.Role == "catalog" ? pointer.Current.Catalog :
                    pointer.Current.AdditionalChunks.Single(x => x.Path == chunk.Path).Object;
                byte[] compressed = await ReadObject(reference.Key);
                using MemoryStream buffer = new MemoryStream(compressed);
                PackChunkIntegrity.VerifyTransfer(buffer, chunk);
                if (chunk.Role is "image" or "plan")
                {
                    OfflinePackMediaAsset expected = media.Single(x => x.Path == chunk.Path);
                    Assert.Equal(expected.Bytes, compressed);
                    PackManifestV1RightsItem right = manifest.Rights.Single(x => x.Id == chunk.RightId);
                    Assert.Equal(expected.Attribution, right.Attribution);
                    Assert.False(right.Transformation);
                    Assert.True(right.Offline);
                    continue;
                }
                buffer.Position = 0;
                PackChunkIntegrity.VerifyGzipExpansion(buffer, chunk);
                buffer.Position = 0;
                using System.IO.Compression.GZipStream gzip = new System.IO.Compression.GZipStream(buffer, System.IO.Compression.CompressionMode.Decompress);
                using StreamReader reader = new StreamReader(gzip);
                string json = await reader.ReadToEndAsync(ct);
                Assert.DoesNotContain("NOT_IN_PACK", json);
                Assert.DoesNotContain("hidden-zone", json);
                Assert.DoesNotContain("hidden-ride", json);
                Assert.DoesNotContain("closed-ride", json);
            }
            output.WriteLine($"APF_OFFLINE_E2E tier={tier} synthetic_items={itemCount} transfer_bytes={manifest.TotalTransferBytes} expanded_bytes={manifest.TotalExpandedBytes} envelope_bytes={envelope.Length}");
            Assert.Equal(DurableBackgroundJobHandlerOutcome.Succeeded, (await handler.HandleAsync(context, ct)).Outcome);

            // Exercise the real read gate and GET-only storage against the just-published
            // fixture, including the Complete media inventory. Setup credentials are not used
            // by the serving path. This is a frozen isolated source, never a production permit.
            await db.GetCollection<BsonDocument>("offlinePackServingState").InsertOneAsync(new BsonDocument
            {
                { "_id", "pilot-v1" }, { "sourceEpoch", 1L }, { "admissionOpen", true },
                { "sourceSnapshotFrozen", true }, { "expiresAtUtc", now.AddMinutes(10).UtcDateTime }
            }, cancellationToken: ct);
            IMongoCollection<BsonDocument> servingPermits = approvalsDb.GetCollection<BsonDocument>("offlinePackServingPermits");
            await servingPermits.InsertOneAsync(new BsonDocument
            {
                { "_id", $"v1:{parkId}:fr:{tier}" }, { "approved", true }, { "sourceEpoch", 1L },
                { "revisionId", request.RevisionId }, { "revisionSequence", request.RevisionSequence },
                { "envelopeSha256", pointer.Current.Envelope.Sha256 }, { "payloadSha256", pointer.Current.PayloadSha256 },
                { "projectionSha256", pointer.Current.ProjectionSha256! }, { "approvalStamp", pointer.Current.ApprovalStamp! },
                { "expiresAtUtc", now.AddMinutes(5).UtcDateTime }
            }, cancellationToken: ct);
            TimeProvider servingClock = new OfflinePackFixtureClock(now);
            MongoOfflinePackServingGate servingGate = new(runtimeDb, approvalReaderDb, settings, new[] { parkId }, servingClock);
            // A matching array member must not grant a scalar permit.
            FilterDefinition<BsonDocument> permitId = Builders<BsonDocument>.Filter.Eq("_id", $"v1:{parkId}:fr:{tier}");
            await servingPermits.UpdateOneAsync(permitId,
                Builders<BsonDocument>.Update.Set("approved", new BsonArray { true }), cancellationToken: ct);
            Assert.Null(await servingGate.ReadPermitAsync(pointer.Current, ct));
            await servingPermits.UpdateOneAsync(permitId,
                Builders<BsonDocument>.Update.Set("approved", true).Set("sourceEpoch", 1.0), cancellationToken: ct);
            Assert.Null(await servingGate.ReadPermitAsync(pointer.Current, ct));
            await servingPermits.UpdateOneAsync(permitId,
                Builders<BsonDocument>.Update.Set("sourceEpoch", 1L), cancellationToken: ct);
            Assert.NotNull(await servingGate.ReadPermitAsync(pointer.Current, ct));
            IOfflinePackReadObjectStore readObjects = new MinioOfflinePackReadObjectStore(readMinio, bucket, imageBucket);
            OfflinePackPublishedArtifactReader artifactReader = new(readObjects, trust, servingClock);
            OfflinePackReadService readService = new(servingGate, publications, approvalReader, artifactReader, servingClock,
                Microsoft.Extensions.Logging.Abstractions.NullLogger<OfflinePackReadService>.Instance);
            OfflinePackReadRequest clientRequest = new(parkId, "fr", tier, "android", "0.2.0", new HashSet<string> { "catalog" });
            await using (OfflinePackReadSession ready = await readService.OpenAsync(clientRequest, null, null, ct))
            {
                Assert.Equal(AmusementPark.Core.OfflinePacks.Readiness.OfflinePackReadDecision.Available, ready.Decision);
                Assert.Equal(manifest.TotalTransferBytes, ready.Artifact!.Manifest.TotalTransferBytes);
                Assert.Null(await mutex.TryAcquireAsync(ct));
            }
            await using (OfflinePackReadSession download = await readService.OpenAsync(clientRequest, request.RevisionId, null, ct))
            {
                Assert.Equal(AmusementPark.Core.OfflinePacks.Readiness.OfflinePackReadDecision.Available, download.Decision);
                Assert.Equal(envelope, download.Bytes);
            }
            await using (OfflinePackReadSession chunk = await readService.OpenAsync(clientRequest, request.RevisionId, "catalog", ct))
            {
                Assert.Equal(AmusementPark.Core.OfflinePacks.Readiness.OfflinePackReadDecision.Available, chunk.Decision);
                Assert.Equal(await ReadObject(pointer.Current.Catalog.Key), chunk.Bytes);
            }
            await using (OfflinePackReadSession old = await readService.OpenAsync(clientRequest, "previous-revision", null, ct))
            {
                Assert.Equal(AmusementPark.Core.OfflinePacks.Readiness.OfflinePackReadDecision.OnlineOnly, old.Decision);
                Assert.Null(old.Bytes);
            }
            await using (OfflinePackReadSession unknown = await readService.OpenAsync(clientRequest, request.RevisionId, "unknown", ct))
            {
                Assert.Equal(AmusementPark.Core.OfflinePacks.Readiness.OfflinePackReadDecision.OnlineOnly, unknown.Decision);
                Assert.Null(unknown.Bytes);
            }
            await using (OfflinePackReadSession oldClient = await readService.OpenAsync(clientRequest with { AppVersion = "0.0.1" }, null, null, ct))
            {
                Assert.Equal(AmusementPark.Core.OfflinePacks.Readiness.OfflinePackReadDecision.OnlineOnly, oldClient.Decision);
                Assert.Null(oldClient.Artifact);
            }
            // Withdraw approval after the first actual object read, while opening a response.
            // A previously successful manifest cannot turn that into a positive authorization.
            int firstRead = 0;
            Mock<IOfflinePackReadObjectStore> withdrawingStore = new(MockBehavior.Strict);
            withdrawingStore.Setup(x => x.ReadVerifiedAsync(It.IsAny<OfflinePackObjectReference>(), It.IsAny<string>(), It.IsAny<CancellationToken>()))
                .Returns(async (OfflinePackObjectReference reference, string mime, CancellationToken token) =>
                {
                    byte[]? content = await readObjects.ReadVerifiedAsync(reference, mime, token);
                    if (Interlocked.Increment(ref firstRead) == 1)
                    {
                        await approvalCollection.UpdateOneAsync(Builders<BsonDocument>.Filter.Empty,
                            Builders<BsonDocument>.Update.Set("approved", false), cancellationToken: token);
                    }
                    return content;
                });
            OfflinePackReadService withdrawal = new(servingGate, publications, approvalReader,
                new OfflinePackPublishedArtifactReader(withdrawingStore.Object, trust, servingClock), servingClock,
                Microsoft.Extensions.Logging.Abstractions.NullLogger<OfflinePackReadService>.Instance);
            await using (OfflinePackReadSession denied = await withdrawal.OpenAsync(clientRequest, request.RevisionId, "catalog", ct))
            {
                Assert.Equal(AmusementPark.Core.OfflinePacks.Readiness.OfflinePackReadDecision.OnlineOnly, denied.Decision);
                Assert.Null(denied.Bytes);
            }
            await approvalCollection.UpdateOneAsync(Builders<BsonDocument>.Filter.Empty,
                Builders<BsonDocument>.Update.Set("approved", true), cancellationToken: ct);
            // Close admission before an editorial/maintenance writer can take the same lock.
            // No lease expiration or timeout is treated as proof that the live reader ended.
            MongoOfflinePackSourceWriteFence sourceWriter = new(runtimeDb);
            await using (OfflinePackReadSession held = await readService.OpenAsync(clientRequest, request.RevisionId, "catalog", ct))
            {
                Assert.Equal(AmusementPark.Core.OfflinePacks.Readiness.OfflinePackReadDecision.Available, held.Decision);
                Assert.Null(await sourceWriter.CloseAndTryEnterAsync(ct));
                await using OfflinePackReadSession blocked = await readService.OpenAsync(clientRequest, request.RevisionId, "catalog", ct);
                Assert.Equal(AmusementPark.Core.OfflinePacks.Readiness.OfflinePackReadDecision.Hidden, blocked.Decision);
                Assert.Null(blocked.Bytes);
            }
            await using (IAsyncDisposable? writerFence = await sourceWriter.CloseAndTryEnterAsync(ct))
            {
                Assert.NotNull(writerFence);
                Assert.Null(await mutex.TryAcquireAsync(ct));
            }
            await using (OfflinePackReadSession stale = await readService.OpenAsync(clientRequest, request.RevisionId, "catalog", ct))
            {
                Assert.NotEqual(AmusementPark.Core.OfflinePacks.Readiness.OfflinePackReadDecision.Available, stale.Decision);
                Assert.Null(stale.Bytes);
            }
            BsonDocument closedState = await db.GetCollection<BsonDocument>("offlinePackServingState")
                .Find(Builders<BsonDocument>.Filter.Eq("_id", "pilot-v1")).SingleAsync(ct);
            Assert.Equal(2L, closedState["sourceEpoch"].ToInt64());
            Assert.False(closedState["admissionOpen"].AsBoolean);
            await parks.UpdateOneAsync(x => x.Id == parkId, Builders<ParkDocument>.Update.Set(x => x.IsVisible, false), cancellationToken: ct);
            await using (OfflinePackReadSession hidden = await readService.OpenAsync(clientRequest, null, null, ct))
            {
                Assert.Equal(AmusementPark.Core.OfflinePacks.Readiness.OfflinePackReadDecision.Hidden, hidden.Decision);
                Assert.Null(hidden.Artifact);
            }
            await parks.UpdateOneAsync(x => x.Id == parkId, Builders<ParkDocument>.Update.Set(x => x.IsVisible, true), cancellationToken: ct);
            output.WriteLine($"APF_OFFLINE_SERVING tier={tier} scoped MinIO read, exact current, withdrawal during verification, live reader fence, closed epoch and visibility passed (isolated fixture only)");

            // The CI fixture owns a private, unversioned bucket with separate scoped identities.
            OfflinePackObjectReference orphan = await store.PutVerifiedAsync("synthetic orphan"u8.ToArray(), "application/json", ct);
            const string cleanupId = "cleanup-v1";
            string endpoint = "127.0.0.1:" + FixturePort("APF_OFFLINE_FIXTURE_MINIO_PORT");
            OfflinePackMaintenanceFence fence = new(runtimeDb, approvalReaderDb, maintenanceMinio, endpoint,
                bucket, imageBucket, "e2emaintenance");
            OfflinePackCleanupService cleanup = new(fence, mutex, new OfflinePackCleanupInventory(runtimeDb),
                new MinioOfflinePackCleanupObjectStore(maintenanceMinio, bucket, imageBucket));
            Assert.Null(await cleanup.TryRunBatchAsync(ct));
            IMongoCollection<BsonDocument> maintenancePermits = approvalsDb.GetCollection<BsonDocument>("offlinePackMaintenancePermits");
            await maintenancePermits.InsertOneAsync(new BsonDocument
            {
                { "_id", cleanupId }, { "runtime", runtimeName }, { "endpoint", endpoint }, { "bucket", bucket },
                { "identity", "e2emaintenance" }, { "exclusiveAccess", true }, { "noSignedUrls", true },
                { "cleanupApproved", new BsonArray { true } }
            }, cancellationToken: ct);
            Assert.Null(await cleanup.TryRunBatchAsync(ct));
            await maintenancePermits.UpdateOneAsync(Builders<BsonDocument>.Filter.Eq("_id", cleanupId),
                Builders<BsonDocument>.Update.Set("cleanupApproved", true), cancellationToken: ct);
            await using (IAsyncDisposable? reading = await servingGate.TryEnterAsync(ct))
            {
                Assert.NotNull(reading);
                Assert.Null(await fence.TryEnterAsync(ct));
                Assert.Equal(0, await cleanup.RunBatchAsync(ct));
            }
            await using (IAsyncDisposable? cleaning = await fence.TryEnterAsync(ct))
            {
                Assert.NotNull(cleaning);
                Assert.Null(await servingGate.TryEnterAsync(ct));
            }
            await using (IAsyncDisposable? writing = await mutex.TryAcquireAsync(ct))
            {
                Assert.NotNull(writing);
                Assert.Equal(0, await cleanup.RunBatchAsync(ct));
            }
            Assert.Equal(1, await cleanup.RunBatchAsync(ct));
            await Assert.ThrowsAsync<Minio.Exceptions.ObjectNotFoundException>(() =>
                readMinio.StatObjectAsync(new StatObjectArgs().WithBucket(bucket).WithObject(orphan.Key), ct));
            byte[] retainedEnvelope = await ReadObject(pointer.Current.Envelope.Key);
            Assert.Equal(envelope, retainedEnvelope);
            Assert.Equal(5 + media.Count, (await new OfflinePackCleanupInventory(runtimeDb).ReadReservationsAsync(ct)).Count);
            Assert.Equal(0, await cleanup.RunBatchAsync(ct));
            output.WriteLine($"APF_OFFLINE_E2E tier={tier} synthetic_items={itemCount} verified signed pack under scoped runtime/approval and separate MinIO writer/reader/maintenance identities; hidden records excluded, exact retry, orphan cleanup and retained manifest");
        }
        finally { Directory.Delete(directory, recursive: true); }

        async Task CreateScopedUserAsync(string user, string password, string database, string role)
        {
            await admin.RunCommandAsync<BsonDocument>(new BsonDocument
            {
                { "createUser", user }, { "pwd", password },
                { "roles", new BsonArray { new BsonDocument { { "role", role }, { "db", database } } } }
            }, cancellationToken: ct);
        }

        static IMinioClient CreateScopedMinioClient(string user, string passwordVariable)
        {
            string password = Environment.GetEnvironmentVariable(passwordVariable)
                ?? throw new InvalidOperationException("Missing scoped MinIO fixture credential.");
            return new MinioClient().WithEndpoint("127.0.0.1", FixturePort("APF_OFFLINE_FIXTURE_MINIO_PORT"))
                .WithCredentials(user, password).WithSSL(false).Build();
        }

        async Task<byte[]> ReadObject(string objectKey)
        {
            using MemoryStream memory = new MemoryStream();
            await readMinio.GetObjectAsync(new GetObjectArgs().WithBucket(bucket).WithObject(objectKey)
                .WithCallbackStream((stream, token) => stream.CopyToAsync(memory, token)), ct);
            return memory.ToArray();
        }
    }

    [OfflinePackIntegrationFact]
    public async Task PublicMediaReaderIncludesOnlyPublishedLocalParkMedia()
    {
        using CancellationTokenSource timeout = new CancellationTokenSource(TimeSpan.FromSeconds(90));
        CancellationToken ct = timeout.Token;
        IMongoDatabase db = CreateFixtureDatabase();
        MongoDbSettings settings = new MongoDbSettings();
        IMongoCollection<ParkDocument> parks = db.GetCollection<ParkDocument>(settings.ParksCollectionName);
        string publicPlanKey = ParkOfficialMapStorageKeys.Build("fixture-park", "plan-public", "v1", "pdf");
        string hiddenPlanKey = ParkOfficialMapStorageKeys.Build("fixture-park", "plan-hidden", "v1", "pdf");
        string foreignPlanKey = ParkOfficialMapStorageKeys.Build("another-park", "plan-foreign", "v1", "pdf");
        string noAltPlanKey = ParkOfficialMapStorageKeys.Build("fixture-park", "plan-no-alt", "v1", "png");
        await parks.InsertOneAsync(new ParkDocument
        {
            Id = "fixture-park", Name = "Synthetic park", IsVisible = true, Status = ParkStatus.Operating,
            OfficialMaps = new()
            {
                new() { Id = "plan-public", Year = 2026, Format = ParkOfficialMapFormat.Pdf, IsVisible = true, LanguageCode = "fr", ContentType = "application/pdf", StorageKey = publicPlanKey },
                new() { Id = "plan-hidden", Year = 2027, Format = ParkOfficialMapFormat.Pdf, IsVisible = false, LanguageCode = "fr", ContentType = "application/pdf", StorageKey = hiddenPlanKey },
                new() { Id = "plan-foreign", Year = 2028, Format = ParkOfficialMapFormat.Pdf, IsVisible = true, LanguageCode = "fr", ContentType = "application/pdf", StorageKey = foreignPlanKey },
                new() { Id = "plan-no-alt", Year = 2029, Format = ParkOfficialMapFormat.Image, IsVisible = true, LanguageCode = "fr", ContentType = "image/png", StorageKey = noAltPlanKey }
            }
        }, cancellationToken: ct);
        IMongoCollection<ImageDocument> images = db.GetCollection<ImageDocument>(settings.ImagesCollectionName);
        ImageDocument Photo(string id, ImageOwnerType owner, string ownerId, bool published) => new()
        {
            Id = id, Path = "fixture/" + id, OwnerType = owner, OwnerId = ownerId, IsPublished = published,
            Category = owner == ImageOwnerType.ParkItem ? ImageCategory.ParkItem : ImageCategory.Park,
            Credits = new() { new() { LanguageCode = "fr", Value = "Synthetic credit " + id } }
        };
        await images.InsertManyAsync(new[]
        {
            Photo("public-park-photo", ImageOwnerType.Park, "fixture-park", true),
            Photo("public-item-photo", ImageOwnerType.ParkItem, "ride-visible", true),
            Photo("hidden-item-photo", ImageOwnerType.ParkItem, "ride-hidden", true),
            Photo("draft-photo", ImageOwnerType.Park, "fixture-park", false),
            Photo("user-photo", ImageOwnerType.User, "fixture-park", true)
        }, cancellationToken: ct);
        IMinioClient minio = new MinioClient().WithEndpoint("127.0.0.1", FixturePort("APF_OFFLINE_FIXTURE_MINIO_PORT"))
            .WithCredentials("apf-fixture", Environment.GetEnvironmentVariable("APF_OFFLINE_FIXTURE_MINIO_PASSWORD")!)
            .WithSSL(false).Build();
        const string bucket = "apf-offline-media-source";
        await minio.MakeBucketAsync(new MakeBucketArgs().WithBucket(bucket), ct);
        byte[] png = Convert.FromBase64String("iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAQAAAC1HAwCAAAAC0lEQVR42mP8/x8AAwMCAO+jRZkAAAAASUVORK5CYII=");
        foreach (string id in new[] { "public-park-photo", "public-item-photo", "hidden-item-photo", "draft-photo", "user-photo" })
        {
            await Put("fixture/" + id + ".png", "image/png", png);
        }
        await Put(publicPlanKey, "application/pdf", "%PDF-1.4\n%%EOF"u8.ToArray());
        await Put(hiddenPlanKey, "application/pdf", "%PDF-1.4\n%%EOF"u8.ToArray());
        await Put(foreignPlanKey, "application/pdf", "%PDF-1.4\n%%EOF"u8.ToArray());
        await Put(noAltPlanKey, "image/png", png);
        OfflinePackCatalogProjection projection = new OfflinePackCatalogProjection(
            new Park { Id = "fixture-park", Name = "Synthetic park", IsVisible = true, Status = ParkStatus.Operating },
            Array.Empty<OfflinePackZoneRecord>(),
            new[] { new OfflinePackItemRecord("ride-visible", "Ride", null, "Attraction", "RollerCoaster") },
            Array.Empty<OfflinePackPointRecord>());
        MinioOfflinePackMediaReader reader = new MinioOfflinePackMediaReader(db, settings, minio, new MinioImageStorageSettings { Bucket = bucket });
        IReadOnlyList<OfflinePackMediaAsset> media = await reader.ReadAsync(projection, "fr", ct);
        Assert.Equal(new[] { "images/items/ride-visible/public-item-photo.png", "images/park/public-park-photo.png", "plans/plan-public.pdf" },
            media.Select(x => x.Path).OrderBy(x => x, StringComparer.Ordinal));
        OfflinePackMediaAsset photo = Assert.Single(media, x => x.PublicId == "public-item-photo");
        Assert.Equal("Synthetic credit public-item-photo", photo.Attribution);
        Assert.Equal(png, photo.Bytes);
        Assert.DoesNotContain(await reader.ReadAsync(projection, "en", ct), x => x.Role == "plan");
        await images.UpdateOneAsync(x => x.Id == "public-item-photo", Builders<ImageDocument>.Update.Set(x => x.IsPublished, false), cancellationToken: ct);
        Assert.NotEqual(OfflinePackProjectionCodec.Fingerprint(projection, media),
            OfflinePackProjectionCodec.Fingerprint(projection, await reader.ReadAsync(projection, "fr", ct)));
        output.WriteLine("APF_OFFLINE_MEDIA public catalogue media only, credits and withdrawal fingerprint passed");

        async Task Put(string path, string mime, byte[] bytes)
        {
            using MemoryStream stream = new MemoryStream(bytes, writable: false);
            await minio.PutObjectAsync(new PutObjectArgs().WithBucket(bucket).WithObject(path)
                .WithStreamData(stream).WithObjectSize(bytes.Length).WithContentType(mime), ct);
        }
    }

    [OfflinePackIntegrationFact]
    public async Task MongoApprovalAndRuntimeIdentitiesCannotCrossWrite()
    {
        using CancellationTokenSource timeout = new CancellationTokenSource(TimeSpan.FromSeconds(90));
        CancellationToken ct = timeout.Token;
        IMongoDatabase rootRuntime = CreateFixtureDatabase();
        IMongoDatabase rootApprovals = CreateFixtureDatabase();
        string runtimeName = rootRuntime.DatabaseNamespace.DatabaseName;
        string approvalName = rootApprovals.DatabaseNamespace.DatabaseName;
        string suffix = Guid.NewGuid().ToString("N");
        string runtimeUser = "runtime_" + suffix;
        string approverUser = "approval_" + suffix;
        string runtimePassword = Convert.ToHexString(RandomNumberGenerator.GetBytes(24));
        string approvalPassword = Convert.ToHexString(RandomNumberGenerator.GetBytes(24));
        IMongoDatabase admin = rootRuntime.Client.GetDatabase("admin");
        const string approvals = "offlinePackApprovals";
        const string publications = "offlinePackPublications";
        await rootApprovals.GetCollection<BsonDocument>(approvals).InsertOneAsync(
            new BsonDocument { { "_id", "fixture" }, { "approved", true } }, cancellationToken: ct);
        await rootRuntime.GetCollection<BsonDocument>(publications).InsertOneAsync(
            new BsonDocument { { "_id", "fixture" }, { "revision", 1 } }, cancellationToken: ct);
        await CreateUser(runtimeUser, runtimePassword, runtimeName, "readWrite");
        await CreateUser(approverUser, approvalPassword, approvalName, "read");

        MongoClient runtime = CreateFixtureMongoClient(runtimeUser, runtimePassword);
        MongoClient approver = CreateFixtureMongoClient(approverUser, approvalPassword);
        IMongoDatabase runtimeDb = runtime.GetDatabase(runtimeName);
        IMongoDatabase runtimeApprovals = runtime.GetDatabase(approvalName);
        IMongoDatabase approverDb = approver.GetDatabase(approvalName);
        IMongoDatabase approverRuntime = approver.GetDatabase(runtimeName);
        Assert.True((await approverDb.GetCollection<BsonDocument>(approvals)
            .Find(Builders<BsonDocument>.Filter.Eq("_id", "fixture")).SingleAsync(ct))["approved"].AsBoolean);
        await runtimeDb.GetCollection<BsonDocument>(publications).UpdateOneAsync(
            Builders<BsonDocument>.Filter.Eq("_id", "fixture"),
            Builders<BsonDocument>.Update.Set("revision", 2), cancellationToken: ct);

        await Denied(runtimeApprovals, new BsonDocument { { "find", approvals }, { "filter", new BsonDocument() } });
        await Denied(runtimeApprovals, Insert(approvals));
        await Denied(approverDb, Insert(approvals));
        await Denied(approverRuntime, Insert(publications));
        await Denied(approverRuntime, new BsonDocument { { "find", publications }, { "filter", new BsonDocument() } });
        await Denied(runtimeApprovals, new BsonDocument
        {
            { "delete", approvals },
            { "deletes", new BsonArray { new BsonDocument { { "q", new BsonDocument("_id", "fixture") }, { "limit", 1 } } } }
        });
        Assert.Equal(1L, await rootApprovals.GetCollection<BsonDocument>(approvals).CountDocumentsAsync(
            Builders<BsonDocument>.Filter.Empty, cancellationToken: ct));
        Assert.True((await rootApprovals.GetCollection<BsonDocument>(approvals)
            .Find(Builders<BsonDocument>.Filter.Eq("_id", "fixture")).SingleAsync(ct))["approved"].AsBoolean);
        Assert.Equal(2, (await rootRuntime.GetCollection<BsonDocument>(publications)
            .Find(Builders<BsonDocument>.Filter.Eq("_id", "fixture")).SingleAsync(ct))["revision"].AsInt32);
        output.WriteLine("APF_OFFLINE_ACL Mongo authenticated separate runtime/approval identities: positive read/write and six forbidden operations passed (fixture only)");

        async Task CreateUser(string user, string password, string database, string role)
        {
            await admin.RunCommandAsync<BsonDocument>(new BsonDocument
            {
                { "createUser", user }, { "pwd", password },
                { "roles", new BsonArray { new BsonDocument { { "role", role }, { "db", database } } } }
            }, cancellationToken: ct);
        }

        static BsonDocument Insert(string collection) => new BsonDocument
        {
            { "insert", collection },
            { "documents", new BsonArray { new BsonDocument("_id", "forbidden") } }
        };

        async Task Denied(IMongoDatabase database, BsonDocument command)
        {
            MongoCommandException exception = await Assert.ThrowsAsync<MongoCommandException>(() =>
                database.RunCommandAsync<BsonDocument>(command, cancellationToken: ct));
            Assert.Equal(13, exception.Code);
        }
    }

    private static IMongoDatabase CreateFixtureDatabase()
    {
        string password = Environment.GetEnvironmentVariable("APF_OFFLINE_FIXTURE_MONGO_PASSWORD")
            ?? throw new InvalidOperationException("Missing isolated Mongo fixture credential.");
        return CreateFixtureMongoClient("apf-fixture-admin", password)
            .GetDatabase("apf_offline_fixture_" + Guid.NewGuid().ToString("N"));
    }

    private static MongoClient CreateFixtureMongoClient(string user, string password)
    {
        int port = FixturePort("APF_OFFLINE_FIXTURE_MONGO_PORT");
        MongoClientSettings settings = MongoClientSettings.FromConnectionString($"mongodb://127.0.0.1:{port}/?directConnection=true");
        settings.ServerSelectionTimeout = TimeSpan.FromSeconds(10);
        settings.Credential = MongoCredential.CreateCredential("admin", user, password);
        return new MongoClient(settings);
    }

    private static int FixturePort(string variable)
    {
        if (Environment.GetEnvironmentVariable("APF_OFFLINE_FIXTURE_ENABLED") != "1"
            || !int.TryParse(Environment.GetEnvironmentVariable(variable), out int port) || port is < 1024 or > 65535)
        {
            throw new InvalidOperationException("Missing isolated fixture port.");
        }
        return port;
    }

    private static OfflinePackBuildRequest Request(int n) => new("fixture-park", $"r{n}", n, "fr", "essential");
    private static OfflinePackPublication Publication(int n) => new(Request(n), Object('a'), Object('b'), new string('c',64))
        { ProjectionSha256 = new string('1', 64), ApprovalStamp = new string('2', 64) };
    private static OfflinePackObjectReference Object(char value)
    {
        string hash = new(value,64);
        return new($"v1/sha256/{hash[..2]}/{hash}", hash, 100);
    }
}
