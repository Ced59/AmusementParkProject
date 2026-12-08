using AmusementPark.Application.Features.OfflinePacks.Models;
using AmusementPark.Application.Features.OfflinePacks.Ports;
using MongoDB.Bson;
using MongoDB.Driver;

namespace AmusementPark.Infrastructure.Persistence.Mongo.Repositories;

/// <summary>Bounded persistent byte and object reservations in one atomic Mongo document.
/// All pack PUTs must use this gate; this is not physical filesystem accounting or an S3 quota.
/// Uncertain writes keep their reservations. No deletion, TTL or reset in this adapter.</summary>
public sealed class OfflinePackStorageBudget(IMongoDatabase database) : IOfflinePackStorageBudget
{
    private const string BudgetId = "storage-v1";
    private readonly IMongoCollection<BsonDocument> collection = database
        .GetCollection<BsonDocument>("offlinePackStorageBudget").WithWriteConcern(WriteConcern.WMajority);

    public async Task<bool> TryReserveAsync(string sha256, long bytes, CancellationToken cancellationToken)
    {
        if (!OfflinePackStorageLimits.IsValid(sha256, bytes))
        {
            return false;
        }
        FilterDefinitionBuilder<BsonDocument> filter = Builders<BsonDocument>.Filter;
        FilterDefinition<BsonDocument> identity = filter.Eq("_id", BudgetId);
        string field = "objects." + sha256;
        BsonDocument? existing = await collection.Find(identity).Project(Builders<BsonDocument>.Projection.Include("_id"))
            .FirstOrDefaultAsync(cancellationToken);
        if (existing is null)
        {
            try
            {
                await collection.InsertOneAsync(new BsonDocument
                {
                    { "_id", BudgetId }, { "objects", new BsonDocument(sha256, bytes) },
                    { "count", 1 }, { "bytes", bytes }
                }, cancellationToken: cancellationToken);
                return true;
            }
            catch (MongoWriteException exception) when (exception.WriteError?.Category == ServerErrorCategory.DuplicateKey) { }
        }
        FilterDefinition<BsonDocument> allowed = identity & filter.Exists(field, false)
            & filter.Lt("count", OfflinePackStorageLimits.MaximumObjects)
            & filter.Lte("bytes", OfflinePackStorageLimits.MaximumReservedBytes - bytes);
        UpdateDefinition<BsonDocument> update = Builders<BsonDocument>.Update.Set(field, bytes).Inc("count", 1).Inc("bytes", bytes);
        UpdateResult result = await collection.UpdateOneAsync(allowed, update, cancellationToken: cancellationToken);
        if (result.ModifiedCount == 1)
        {
            return true;
        }
        // A replay of the exact digest and length remains valid at the hard limit.
        return await collection.Find(identity & filter.Eq(field, bytes))
            .Project(Builders<BsonDocument>.Projection.Include("_id"))
            .FirstOrDefaultAsync(cancellationToken) is not null;
    }
}
