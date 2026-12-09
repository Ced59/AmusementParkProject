using AmusementPark.Application.Features.OfflinePacks.Ports;
using MongoDB.Bson;
using MongoDB.Driver;

namespace AmusementPark.Infrastructure.Persistence.Mongo.Repositories;

/// <summary>Internal staging writer interlock: close admission and invalidate the epoch
/// before waiting for a shared exclusive lock. No TTL, no implicit reopening, no source
/// mutation here. Only a caller holding the returned handle may proceed with a write.
/// Production registration requires a complete audit of every catalogue/media writer.</summary>
public sealed class MongoOfflinePackSourceWriteFence
{
    private readonly IMongoCollection<BsonDocument> control;
    private readonly IOfflinePackGenerationLock mutex;

    public MongoOfflinePackSourceWriteFence(IMongoDatabase database)
    {
        control = database.GetCollection<BsonDocument>("offlinePackServingState")
            .WithReadPreference(ReadPreference.Primary).WithWriteConcern(WriteConcern.WMajority);
        mutex = new OfflinePackGenerationLock(database);
    }

    public async Task<IAsyncDisposable?> CloseAndTryEnterAsync(CancellationToken cancellationToken)
    {
        FilterDefinition<BsonDocument> valid = Builders<BsonDocument>.Filter.Eq("_id", "pilot-v1")
            & Builders<BsonDocument>.Filter.Gt("sourceEpoch", 0L)
            & Builders<BsonDocument>.Filter.Lt("sourceEpoch", long.MaxValue);
        // No upsert: an unprovisioned or malformed state is not a permission.
        await control.UpdateOneAsync(valid & Builders<BsonDocument>.Filter.Eq("admissionOpen", true),
            Builders<BsonDocument>.Update.Set("admissionOpen", false)
                .Set("sourceSnapshotFrozen", false).Inc("sourceEpoch", 1L), cancellationToken: cancellationToken);
        BsonDocument? closed = await control.Find(valid
            & Builders<BsonDocument>.Filter.Eq("admissionOpen", false)
            & Builders<BsonDocument>.Filter.Eq("sourceSnapshotFrozen", false))
            .Project<BsonDocument>(Builders<BsonDocument>.Projection.Include("_id"))
            .FirstOrDefaultAsync(cancellationToken);
        if (closed is null)
        {
            return null;
        }
        // A live reader owns this same durable mutex. A failed acquisition must
        // not permit the writer to proceed; admission stays closed for later retry.
        return await mutex.TryAcquireAsync(cancellationToken);
    }
}
