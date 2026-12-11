using AmusementPark.Application.Features.OfflinePacks.Models;
using AmusementPark.Application.Features.OfflinePacks.Ports;
using MongoDB.Bson;
using MongoDB.Driver;

namespace AmusementPark.Infrastructure.Persistence.Mongo.Repositories;

/// <summary>Production-oriented source invalidation primitive, not registered yet.
/// A writer must acquire the common pack mutex and durably invalidate its affected
/// parks BEFORE changing any projected catalogue or media data. Unknown scope
/// invalidates globally. No TTL, reopening, approval creation or catalogue mutation.</summary>
public sealed class MongoOfflinePackLiveSourceFence
{
    internal const string CollectionName = "offlinePackLiveSourceEpochs";
    internal const string GlobalId = "global-v1";
    internal const int MaximumParkIds = 128;
    private readonly IMongoCollection<BsonDocument> epochs;
    private readonly IOfflinePackGenerationLock mutex;

    public MongoOfflinePackLiveSourceFence(IMongoDatabase database)
    {
        epochs = database.GetCollection<BsonDocument>(CollectionName)
            .WithReadPreference(ReadPreference.Primary).WithWriteConcern(WriteConcern.WMajority);
        mutex = new OfflinePackGenerationLock(database);
    }

    /// <summary>Null denotes an unknown or global impact, not an empty set.
    /// The caller may mutate only while holding the non-null returned handle.
    /// A failed or partial invalidation never authorizes a source mutation.</summary>
    public async Task<IAsyncDisposable?> TryEnterAsync(IReadOnlyCollection<string>? parkIds, CancellationToken cancellationToken)
    {
        cancellationToken.ThrowIfCancellationRequested();
        string[] ids;
        if (parkIds is null)
        {
            ids = new[] { GlobalId };
        }
        else
        {
            string[] requested = parkIds.ToArray();
            if (requested.Length is < 1 or > MaximumParkIds
                || requested.Distinct(StringComparer.Ordinal).Count() != requested.Length
                || requested.Any(id => !OfflinePackBuildRequest.IsValidScope(id, "fr", "essential")))
            {
                throw new ArgumentException("Invalid bounded source mutation scope.", nameof(parkIds));
            }
            ids = requested.OrderBy(x => x, StringComparer.Ordinal).Select(ParkKey).ToArray();
        }
        IAsyncDisposable? handle = await mutex.TryAcquireAsync(cancellationToken);
        if (handle is null)
        {
            return null;
        }
        try
        {
            foreach (string id in ids)
            {
                cancellationToken.ThrowIfCancellationRequested();
                await epochs.UpdateOneAsync(Builders<BsonDocument>.Filter.Eq("_id", id),
                    Builders<BsonDocument>.Update.Set("epoch", Guid.NewGuid().ToString("N")),
                    new UpdateOptions { IsUpsert = true }, cancellationToken);
            }
            cancellationToken.ThrowIfCancellationRequested();
            return handle;
        }
        catch
        {
            await handle.DisposeAsync();
            throw;
        }
    }

    /// <summary>Publication preparation ONLY, under the already-held common mutex.
    /// Initializing missing epochs never repairs malformed epochs, grants rights,
    /// or qualifies a projection. The publication must independently bind these
    /// exact values after its source and rights checks.</summary>
    public async Task<OfflinePackLiveSourceStamp?> InitializeUnderLockAsync(string parkId, CancellationToken cancellationToken)
    {
        if (!OfflinePackBuildRequest.IsValidScope(parkId, "fr", "essential"))
        {
            return null;
        }
        foreach (string id in new[] { GlobalId, ParkKey(parkId) })
        {
            await epochs.UpdateOneAsync(Builders<BsonDocument>.Filter.Eq("_id", id),
                Builders<BsonDocument>.Update.SetOnInsert("epoch", Guid.NewGuid().ToString("N")),
                new UpdateOptions { IsUpsert = true }, cancellationToken);
        }
        return await ReadUnderLockAsync(parkId, cancellationToken);
    }

    /// <summary>Reader/publication caller must hold the same common mutex.
    /// No positive cache, no default generation for missing or corrupt evidence.</summary>
    public async Task<OfflinePackLiveSourceStamp?> ReadUnderLockAsync(string parkId, CancellationToken cancellationToken)
    {
        if (!OfflinePackBuildRequest.IsValidScope(parkId, "fr", "essential"))
        {
            return null;
        }
        string park = ParkKey(parkId);
        List<BsonDocument> documents = await epochs.Find(
            Builders<BsonDocument>.Filter.In("_id", new[] { GlobalId, park }))
            .Limit(3).ToListAsync(cancellationToken);
        if (documents.Count != 2)
        {
            return null;
        }
        string? globalEpoch = ReadEpoch(documents, GlobalId);
        string? parkEpoch = ReadEpoch(documents, park);
        return globalEpoch is not null && parkEpoch is not null
            ? new OfflinePackLiveSourceStamp(globalEpoch, parkEpoch) : null;
    }

    private static string ParkKey(string parkId) => "park-v1:" + parkId;

    private static string? ReadEpoch(IReadOnlyList<BsonDocument> documents, string id)
    {
        BsonDocument? document = documents.SingleOrDefault(x => x["_id"].IsString && x["_id"].AsString == id);
        if (document is null || !document.TryGetValue("epoch", out BsonValue value) || !value.IsString
            || !Guid.TryParseExact(value.AsString, "N", out Guid parsed) || parsed == Guid.Empty
            || parsed.ToString("N") != value.AsString)
        {
            return null;
        }
        return value.AsString;
    }
}
