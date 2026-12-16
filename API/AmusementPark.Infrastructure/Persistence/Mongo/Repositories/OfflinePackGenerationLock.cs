using AmusementPark.Application.Features.OfflinePacks.Ports;
using MongoDB.Bson;
using MongoDB.Driver;

namespace AmusementPark.Infrastructure.Persistence.Mongo.Repositories;

/// <summary>Crash-safe fail-closed mutex. Do not configure TTL or steal a stale owner:
/// an expired lease could otherwise let two writers perform external IO simultaneously.</summary>
public sealed class OfflinePackGenerationLock : IOfflinePackGenerationLock
{
    private readonly string identity;
    private readonly IMongoCollection<BsonDocument> collection;

    public OfflinePackGenerationLock(IMongoDatabase database) : this(database, LockId) { }

    internal static OfflinePackGenerationLock Readers(IMongoDatabase database) => new(database, "pack-readers-v1");

    private OfflinePackGenerationLock(IMongoDatabase database, string identity)
    {
        this.identity = identity;
        collection = database.GetCollection<BsonDocument>("offlinePackGenerationLocks").WithWriteConcern(WriteConcern.WMajority);
    }

    internal const string LockId = "generation-v1";

    public async Task<IAsyncDisposable?> TryAcquireAsync(CancellationToken cancellationToken)
    {
        string owner = Guid.NewGuid().ToString("N");
        try
        {
            await collection.InsertOneAsync(new BsonDocument
            {
                { "_id", identity }, { "owner", owner }, { "acquiredAtUtc", DateTime.UtcNow }
            }, cancellationToken: cancellationToken);
            return new OfflinePackGenerationLockHandle(collection, owner, identity);
        }
        catch (MongoWriteException exception) when (exception.WriteError?.Category == ServerErrorCategory.DuplicateKey)
        {
            return null;
        }
    }
}
