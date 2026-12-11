using System.Text.RegularExpressions;
using AmusementPark.Application.Features.OfflinePacks.Models;
using AmusementPark.Application.Features.OfflinePacks.Ports;
using MongoDB.Bson;
using MongoDB.Driver;

namespace AmusementPark.Infrastructure.Persistence.Mongo.Repositories;

/// <summary>Global, persistent cap on outstanding generation reservations. Successful slots
/// are recyclable only with exact durable publication proof under the generation mutex.
/// No TTL or release based on a missing job. Quota cannot be increased by request parameters.</summary>
public sealed class OfflinePackAdmissionLedger : IOfflinePackAdmissionLedger
{
    public const int MaximumPilotReservations = 32;
    private const string LedgerId = "pilot-v1";
    private static readonly Regex KeyPattern = new(@"\Aoffline-pack:v1:[a-f0-9]{64}\z", RegexOptions.CultureInvariant);
    private readonly IMongoCollection<BsonDocument> collection;
    private readonly OfflinePackPublicationRepository publications;

    public OfflinePackAdmissionLedger(IMongoDatabase database)
    {
        collection = database.GetCollection<BsonDocument>("offlinePackAdmission")
            .WithWriteConcern(WriteConcern.WMajority);
        publications = new OfflinePackPublicationRepository(database);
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

    public async Task<bool> ReleaseCommittedAsync(OfflinePackBuildRequest request, CancellationToken cancellationToken)
    {
        if (!request.IsValid() || !await publications.IsCommittedAsync(request, cancellationToken))
        {
            return false;
        }
        // The generation mutex must be held by the caller. Use an exact CAS as a
        // second line of defence against an unexpected concurrent ledger update.
        FilterDefinition<BsonDocument> identity = Builders<BsonDocument>.Filter.Eq("_id", LedgerId);
        BsonDocument? document = await collection.Find(identity).FirstOrDefaultAsync(cancellationToken);
        if (document is null)
        {
            return true;
        }
        if (!document.TryGetValue("keys", out BsonValue rawKeys) || !rawKeys.IsBsonArray
            || !document.TryGetValue("count", out BsonValue rawCount) || !rawCount.IsInt32)
        {
            throw new InvalidOperationException("pack_admission_ledger");
        }
        BsonArray keys = rawKeys.AsBsonArray;
        int count = rawCount.AsInt32;
        if (count < 0 || count > MaximumPilotReservations || keys.Count != count
            || keys.Any(x => !x.IsString || !KeyPattern.IsMatch(x.AsString))
            || keys.Select(x => x.AsString).Distinct(StringComparer.Ordinal).Count() != count)
        {
            throw new InvalidOperationException("pack_admission_ledger");
        }
        string key = request.IdempotencyKey;
        if (!keys.Contains(new BsonString(key)))
        {
            return true;
        }
        FilterDefinition<BsonDocument> filter = identity
            & Builders<BsonDocument>.Filter.Eq("count", count)
            & Builders<BsonDocument>.Filter.Eq("keys", keys);
        UpdateDefinition<BsonDocument> update = Builders<BsonDocument>.Update.Pull("keys", key).Inc("count", -1);
        UpdateResult result = await collection.UpdateOneAsync(filter, update, cancellationToken: cancellationToken);
        return result.ModifiedCount == 1;
    }
}
