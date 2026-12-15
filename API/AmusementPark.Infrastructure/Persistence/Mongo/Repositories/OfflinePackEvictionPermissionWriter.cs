using AmusementPark.Application.Features.OfflinePacks.Models;
using AmusementPark.Application.Features.OfflinePacks.Services;
using MongoDB.Bson;
using MongoDB.Driver;

namespace AmusementPark.Infrastructure.Persistence.Mongo.Repositories;

/// <summary>Independent operator adapter, never registered in the runtime API.
/// The same durable mutex as eviction excludes permission changes between read and detach.
/// Deployment must restrict approval writes to this protocol, and separately qualify the
/// operator's narrow lock ACL. No initial provisioning, automatic approvals or lock stealing.</summary>
public sealed class OfflinePackEvictionPermissionWriter
{
    private readonly IMongoCollection<BsonDocument> permissions;
    private readonly OfflinePackGenerationLock mutex;

    public OfflinePackEvictionPermissionWriter(IMongoDatabase runtimeLockDatabase, IMongoDatabase approvalWriteDatabase)
    {
        if (runtimeLockDatabase.DatabaseNamespace.DatabaseName == approvalWriteDatabase.DatabaseNamespace.DatabaseName)
        {
            throw new ArgumentException("Separate approval database required.", nameof(approvalWriteDatabase));
        }
        mutex = new OfflinePackGenerationLock(runtimeLockDatabase);
        permissions = approvalWriteDatabase.GetCollection<BsonDocument>(OfflinePackEvictionPermissionReader.CollectionName)
            .WithReadPreference(ReadPreference.Primary).WithReadConcern(ReadConcern.Majority)
            .WithWriteConcern(WriteConcern.WMajority);
    }

    /// <summary>Explicit operator bootstrap only. Creates a disabled, empty version 1
    /// exactly once under the generation mutex; never resets or repairs an existing snapshot.
    /// No runtime registration or automatic invocation.</summary>
    public async Task<bool> TryInitializeDisabledAsync(CancellationToken cancellationToken)
    {
        cancellationToken.ThrowIfCancellationRequested();
        IAsyncDisposable? handle = await mutex.TryAcquireAsync(cancellationToken);
        if (handle is null)
        {
            return false;
        }

        bool writeInDoubt = false;
        try
        {
            FilterDefinition<BsonDocument> identity = Builders<BsonDocument>.Filter.Eq("_id", OfflinePackEvictionPermissionReader.SnapshotId);
            if (await permissions.Find(identity).FirstOrDefaultAsync(cancellationToken) is not null)
            {
                return false;
            }

            cancellationToken.ThrowIfCancellationRequested();
            // The majority insert may have succeeded even if the caller sees an error.
            // Retain the shared mutex on any uncertain outcome, as for replacement.
            writeInDoubt = true;
            await permissions.InsertOneAsync(CreateDisabledSnapshot(), cancellationToken: cancellationToken);
            writeInDoubt = false;
            return true;
        }
        finally
        {
            if (!writeInDoubt)
            {
                await handle.DisposeAsync();
            }
        }
    }

    internal static BsonDocument CreateDisabledSnapshot() => new()
    {
        { "_id", OfflinePackEvictionPermissionReader.SnapshotId },
        { "version", 1L },
        { "enabled", false },
        { "revisions", new BsonArray() }
    };

    public async Task<bool> TryReplaceAsync(long expectedVersion, bool enabled,
        IReadOnlyCollection<OfflinePackBuildRequest> revisions, CancellationToken cancellationToken)
    {
        cancellationToken.ThrowIfCancellationRequested();
        if (expectedVersion is <= 0 or long.MaxValue || revisions.Count > OfflinePackCleanupPlanner.MaximumScopes)
        {
            return false;
        }

        BsonDocument replacement = new()
        {
            { "_id", OfflinePackEvictionPermissionReader.SnapshotId },
            { "version", expectedVersion + 1 },
            { "enabled", enabled },
            { "revisions", new BsonArray(revisions.Take(OfflinePackCleanupPlanner.MaximumScopes + 1).Select(request =>
                new BsonDocument
                {
                    { "parkId", request.ParkId }, { "locale", request.Locale }, { "tier", request.Tier },
                    { "revisionId", request.RevisionId }, { "revisionSequence", request.RevisionSequence }
                })) }
        };
        if (!OfflinePackEvictionPermissionReader.TryDecodeSnapshot(replacement, out _, out _, out _))
        {
            return false;
        }

        IAsyncDisposable? handle = await mutex.TryAcquireAsync(cancellationToken);
        if (handle is null)
        {
            return false;
        }

        bool writeInDoubt = false;
        try
        {
            FilterDefinition<BsonDocument> identity = Builders<BsonDocument>.Filter.Eq("_id", OfflinePackEvictionPermissionReader.SnapshotId);
            BsonDocument? current = await permissions.Find(identity).FirstOrDefaultAsync(cancellationToken);
            if (!OfflinePackEvictionPermissionReader.TryDecodeSnapshot(current, out long version, out _, out _)
                || version != expectedVersion)
            {
                return false;
            }

            cancellationToken.ThrowIfCancellationRequested();
            // An exception after sending a write may leave its outcome unknown. Keep
            // the non-expiring mutex in that case, even on cancellation, until an
            // operator proves quiescence. Never allow eviction to race a late write.
            writeInDoubt = true;
            ReplaceOneResult result = await permissions.ReplaceOneAsync(identity
                & Builders<BsonDocument>.Filter.Eq("version", expectedVersion),
                replacement, new ReplaceOptions { IsUpsert = false }, cancellationToken);
            writeInDoubt = !result.IsAcknowledged;
            return result.IsAcknowledged && result.ModifiedCount == 1;
        }
        finally
        {
            if (!writeInDoubt)
            {
                await handle.DisposeAsync();
            }
        }
    }
}
