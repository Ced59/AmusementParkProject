using AmusementPark.Application.Features.OfflinePacks.Ports;
using MongoDB.Bson;
using MongoDB.Driver;

namespace AmusementPark.Infrastructure.Persistence.Mongo.Repositories;

/// <summary>Internal writer interlock: close admission and invalidate the epoch before
/// waiting for the shared exclusive lock. Revalidate exact closed state while holding
/// it. No implicit reopening or source mutation. All state publishers must participate
/// in this same mutex; production still requires an exhaustive writer/ACL audit.</summary>
public sealed class MongoOfflinePackSourceWriteFence
{
    private readonly IMongoCollection<BsonDocument> control;
    private readonly IOfflinePackGenerationLock mutex;

    public MongoOfflinePackSourceWriteFence(IMongoDatabase database)
        : this(database, new OfflinePackGenerationLock(database))
    {
    }

    internal MongoOfflinePackSourceWriteFence(IMongoDatabase database, IOfflinePackGenerationLock mutex)
    {
        control = database.GetCollection<BsonDocument>("offlinePackServingState")
            .WithReadPreference(ReadPreference.Primary).WithReadConcern(ReadConcern.Majority)
            .WithWriteConcern(WriteConcern.WMajority);
        this.mutex = mutex;
    }

    public async Task<IAsyncDisposable?> CloseAndTryEnterAsync(CancellationToken cancellationToken)
    {
        cancellationToken.ThrowIfCancellationRequested();
        FilterDefinition<BsonDocument> identity = Builders<BsonDocument>.Filter.Eq("_id", "pilot-v1");
        BsonDocument? before = await control.Find(identity).FirstOrDefaultAsync(cancellationToken);
        if (!TryReadState(before, out long epoch, out bool open))
        {
            return null;
        }
        if (open)
        {
            // Mongo query equality can match array members; expression equality and
            // the numeric type guard require the exact scalar state for this CAS.
            FilterDefinition<BsonDocument> exactOpen = new BsonDocument("$expr", new BsonDocument("$and", new BsonArray
            {
                new BsonDocument("$eq", new BsonArray { "$sourceEpoch", epoch }),
                new BsonDocument("$in", new BsonArray { new BsonDocument("$type", "$sourceEpoch"), new BsonArray { "int", "long" } }),
                new BsonDocument("$eq", new BsonArray { "$admissionOpen", true }),
                new BsonDocument("$eq", new BsonArray { "$sourceSnapshotFrozen", true })
            }));
            await control.UpdateOneAsync(identity & exactOpen,
                Builders<BsonDocument>.Update.Set("admissionOpen", false)
                    .Set("sourceSnapshotFrozen", false).Inc("sourceEpoch", 1L), cancellationToken: cancellationToken);
        }
        BsonDocument? closed = await control.Find(identity).FirstOrDefaultAsync(cancellationToken);
        if (!TryReadState(closed, out long closedEpoch, out bool stillOpen) || stillOpen)
        {
            return null;
        }

        IAsyncDisposable? handle = await mutex.TryAcquireAsync(cancellationToken);
        if (handle is null)
        {
            return null;
        }
        bool admitted = false;
        try
        {
            // Closing before acquiring the lock drains the live reader. A subsequent
            // reopen or epoch change during acquisition must not authorize this write.
            BsonDocument? locked = await control.Find(identity).FirstOrDefaultAsync(cancellationToken);
            cancellationToken.ThrowIfCancellationRequested();
            admitted = TryReadState(locked, out long lockedEpoch, out bool reopened)
                && !reopened && lockedEpoch == closedEpoch;
            return admitted ? handle : null;
        }
        finally
        {
            if (!admitted)
            {
                await handle.DisposeAsync();
            }
        }
    }

    internal static bool TryReadState(BsonDocument? document, out long epoch, out bool open)
    {
        epoch = 0;
        open = false;
        if (document is null
            || !document.TryGetValue("_id", out BsonValue id) || !id.IsString || id.AsString != "pilot-v1"
            || !document.TryGetValue("sourceEpoch", out BsonValue stamp) || !(stamp.IsInt32 || stamp.IsInt64)
            || stamp.ToInt64() is <= 0 or long.MaxValue
            || !document.TryGetValue("admissionOpen", out BsonValue admission) || !admission.IsBoolean
            || !document.TryGetValue("sourceSnapshotFrozen", out BsonValue frozen) || !frozen.IsBoolean
            || admission.AsBoolean != frozen.AsBoolean)
        {
            return false;
        }
        epoch = stamp.ToInt64();
        open = admission.AsBoolean;
        return true;
    }
}
