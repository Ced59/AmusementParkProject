using MongoDB.Bson;
using MongoDB.Driver;

namespace AmusementPark.Infrastructure.Persistence.Mongo.Repositories;

internal sealed class OfflinePackGenerationLockHandle(
    IMongoCollection<BsonDocument> collection, string owner) : IAsyncDisposable
{
    private int disposed;

    public async ValueTask DisposeAsync()
    {
        if (Interlocked.Exchange(ref disposed, 1) != 0)
        {
            return;
        }
        // A cancelled job still releases its own lock; never delete another owner's lock.
        // On uncertain failure, stop safely and require operator recovery.
        using CancellationTokenSource timeout = new CancellationTokenSource(TimeSpan.FromSeconds(10));
        FilterDefinition<BsonDocument> filter = Builders<BsonDocument>.Filter.Eq("_id", OfflinePackGenerationLock.LockId)
            & Builders<BsonDocument>.Filter.Eq("owner", owner);
        await collection.DeleteOneAsync(filter, timeout.Token);
    }
}
