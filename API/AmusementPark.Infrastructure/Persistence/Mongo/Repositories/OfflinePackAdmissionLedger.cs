using AmusementPark.Application.Features.OfflinePacks.Models;
using AmusementPark.Application.Features.OfflinePacks.Ports;
using MongoDB.Bson;
using MongoDB.Driver;

namespace AmusementPark.Infrastructure.Persistence.Mongo.Repositories;

/// <summary>Global, persistent hard cap on distinct pilot revision requests, using a single Mongo
/// document and atomic conditional updates (no read/count/write race, no replica-set transaction).
/// No TTL or automatic reset. Quota cannot be increased by request parameters.</summary>
public sealed class OfflinePackAdmissionLedger : IOfflinePackAdmissionLedger
{
    public const int MaximumPilotReservations = 32;
    private const string LedgerId = "pilot-v1";
    private readonly IMongoCollection<BsonDocument> collection;

    public OfflinePackAdmissionLedger(IMongoDatabase database)
    {
        collection = database.GetCollection<BsonDocument>("offlinePackAdmission")
            .WithWriteConcern(WriteConcern.WMajority);
    }

    public async Task<bool> IsReservedAsync(OfflinePackBuildRequest request, CancellationToken cancellationToken)
    {
        if (!request.IsValid())
        {
            return false;
        }
        FilterDefinition<BsonDocument> filter = Builders<BsonDocument>.Filter.Eq("_id", LedgerId)
            & Builders<BsonDocument>.Filter.AnyEq("keys", request.IdempotencyKey);
        return await collection.Find(filter).Project(Builders<BsonDocument>.Projection.Include("_id"))
            .FirstOrDefaultAsync(cancellationToken) is not null;
    }

    public async Task<bool> TryReserveAsync(OfflinePackBuildRequest request, CancellationToken cancellationToken)
    {
        if (!request.IsValid())
        {
            return false;
        }
        string key = request.IdempotencyKey;
        FilterDefinition<BsonDocument> identity = Builders<BsonDocument>.Filter.Eq("_id", LedgerId);
        BsonDocument? existing = await collection.Find(identity).Project(Builders<BsonDocument>.Projection.Include("_id"))
            .FirstOrDefaultAsync(cancellationToken);
        if (existing is null)
        {
            try
            {
                await collection.InsertOneAsync(new BsonDocument
                {
                    { "_id", LedgerId }, { "keys", new BsonArray { key } }, { "count", 1 }
                }, cancellationToken: cancellationToken);
                return true;
            }
            catch (MongoWriteException exception) when (exception.WriteError?.Category == ServerErrorCategory.DuplicateKey)
            {
                // A concurrent caller created it. Proceed through the same bounded update.
            }
        }
        FilterDefinition<BsonDocument> filter = identity & Builders<BsonDocument>.Filter.Lt("count", MaximumPilotReservations)
            & Builders<BsonDocument>.Filter.Not(Builders<BsonDocument>.Filter.AnyEq("keys", key));
        UpdateDefinition<BsonDocument> update = Builders<BsonDocument>.Update.AddToSet("keys", key).Inc("count", 1);
        UpdateResult result = await collection.UpdateOneAsync(filter, update, cancellationToken: cancellationToken);
        if (result.ModifiedCount == 1)
        {
            return true;
        }
        return await IsReservedAsync(request, cancellationToken);
    }
}
