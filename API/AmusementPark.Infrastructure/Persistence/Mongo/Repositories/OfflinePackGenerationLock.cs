using AmusementPark.Application.Features.OfflinePacks.Ports;
using MongoDB.Bson;
using MongoDB.Driver;

namespace AmusementPark.Infrastructure.Persistence.Mongo.Repositories;

/// <summary>Crash-safe fail-closed mutex. Do not configure TTL or steal a stale owner:
/// an expired lease could otherwise let two writers perform external IO simultaneously.</summary>
public sealed class OfflinePackGenerationLock(IMongoDatabase database) : IOfflinePackGenerationLock
{
    internal const string LockId = "generation-v1";
    private readonly IMongoCollection<BsonDocument> collection = database
        .GetCollection<BsonDocument>("offlinePackGenerationLocks").WithWriteConcern(WriteConcern.WMajority);

    public async Task<IAsyncDisposable?> TryAcquireAsync(CancellationToken cancellationToken)
    {
        string owner = Guid.NewGuid().ToString("N");
        try
        {
            await collection.InsertOneAsync(new BsonDocument
            {
                { "_id", LockId }, { "owner", owner }, { "acquiredAtUtc", DateTime.UtcNow }
            }, cancellationToken: cancellationToken);
            return new OfflinePackGenerationLockHandle(collection, owner);
        }
        catch (MongoWriteException exception) when (exception.WriteError?.Category == ServerErrorCategory.DuplicateKey)
        {
            return null;
        }
    }
}
