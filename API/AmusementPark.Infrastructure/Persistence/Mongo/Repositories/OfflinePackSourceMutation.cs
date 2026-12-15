using AmusementPark.Infrastructure.Configuration.Mongo;
using MongoDB.Driver;

namespace AmusementPark.Infrastructure.Persistence.Mongo.Repositories;

/// <summary>When enabled, all Essential catalogue writers close admission and drain
/// readers before dispatch. No automatic reopen. A write with unknown outcome
/// retains the durable mutex until independently proven quiescent.</summary>
internal sealed class OfflinePackSourceMutation
{
    private readonly MongoOfflinePackSourceWriteFence? fence;

    internal OfflinePackSourceMutation(IMongoDatabase database, MongoDbSettings settings)
    {
        if (settings.OfflinePackSourceFenceEnabled)
        {
            fence = new MongoOfflinePackSourceWriteFence(database);
        }
    }

    internal IMongoCollection<T> RequireAcknowledgement<T>(IMongoCollection<T> collection) =>
        fence is null ? collection : collection.WithWriteConcern(WriteConcern.WMajority);

    internal Task RunAsync(Func<Task> write, CancellationToken cancellationToken) =>
        fence is null ? write() : GuardAsync(async () =>
        {
            await write();
            return true;
        }, cancellationToken);

    internal Task<T> RunAsync<T>(Func<Task<T>> write, CancellationToken cancellationToken) =>
        fence is null ? write() : GuardAsync(write, cancellationToken);

    private async Task<T> GuardAsync<T>(Func<Task<T>> write, CancellationToken cancellationToken)
    {
        cancellationToken.ThrowIfCancellationRequested();
        IAsyncDisposable handle = await fence!.CloseAndTryEnterAsync(cancellationToken)
            ?? throw new InvalidOperationException("offline_pack_source_busy");
        if (cancellationToken.IsCancellationRequested)
        {
            await handle.DisposeAsync();
            cancellationToken.ThrowIfCancellationRequested();
        }
        // Never dispose on an ambiguous dispatch. A late server-side write must
        // not cross a subsequent reopen after cancellation or a lost response.
        T result = await write();
        await handle.DisposeAsync();
        return result;
    }
}
