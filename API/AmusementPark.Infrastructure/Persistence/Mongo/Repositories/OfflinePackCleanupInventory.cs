using AmusementPark.Application.Features.OfflinePacks.Models;
using AmusementPark.Application.Features.OfflinePacks.Ports;
using AmusementPark.Application.Features.OfflinePacks.Services;
using MongoDB.Bson;
using MongoDB.Driver;

namespace AmusementPark.Infrastructure.Persistence.Mongo.Repositories;

/// <summary>Bounded maintenance inventory under both reader and writer locks.</summary>
public sealed class OfflinePackCleanupInventory(IMongoDatabase database) : IOfflinePackCleanupInventory
{
    internal const int PublicationPageSize = 8;
    private readonly IMongoCollection<BsonDocument> publications = database.GetCollection<BsonDocument>("offlinePackPublications")
        .WithReadPreference(ReadPreference.Primary).WithReadConcern(ReadConcern.Majority);
    private readonly IMongoCollection<BsonDocument> budget = database.GetCollection<BsonDocument>("offlinePackStorageBudget")
        .WithReadPreference(ReadPreference.Primary).WithReadConcern(ReadConcern.Majority).WithWriteConcern(WriteConcern.WMajority);
    private static FilterDefinition<BsonDocument> Identity => Builders<BsonDocument>.Filter.Eq("_id", "storage-v1");

    public async Task<IReadOnlyList<OfflinePackPublicationState>> ReadPublicationsAsync(CancellationToken cancellationToken) =>
        (await ReadEvictionInventoryAsync(cancellationToken)).Publications;

    public async Task<OfflinePackEvictionInventorySnapshot> ReadEvictionInventoryAsync(CancellationToken cancellationToken)
    {
        // Both external fences are held by the service throughout this complete
        // scan and subsequent cleanup. Never return a partial cursor as evidence.
        using IAsyncCursor<BsonDocument> cursor = await publications.Find(Builders<BsonDocument>.Filter.Empty,
                new FindOptions { BatchSize = PublicationPageSize })
            .Sort(Builders<BsonDocument>.Sort.Ascending("_id"))
            .Limit(OfflinePackCleanupPlanner.MaximumScopes + 1).ToCursorAsync(cancellationToken);
        List<OfflinePackPublicationState> states = new();
        HashSet<OfflinePackBuildRequest> fullHistory = new();
        int scanned = 0;
        while (await cursor.MoveNextAsync(cancellationToken))
        {
            foreach (BsonDocument document in cursor.Current)
            {
                cancellationToken.ThrowIfCancellationRequested();
                if (scanned++ == OfflinePackCleanupPlanner.MaximumScopes)
                {
                    throw new FormatException("pack_cleanup_scopes");
                }
                if (document.Contains("detached"))
                {
                    // Validate all tombstones before omitting their metadata-only entries.
                    // They still count towards the existing conservative scan ceiling.
                    _ = OfflinePackPublicationRepository.DecodeDetached(document);
                    continue;
                }
                OfflinePackPublicationState state = OfflinePackPublicationRepository.Decode(document);
                OfflinePackBuildRequest request = state.Current.Request;
                if (!document.TryGetValue("_id", out BsonValue id) || !id.IsString
                    || id.AsString != $"v1:{request.ParkId}:{request.Locale}:{request.Tier}")
                {
                    throw new FormatException("pack_cleanup_scope_identity");
                }
                // Decode validates the complete history first. Retired entries
                // carry no object references and need not accumulate in memory.
                if (state.Retired.Count == OfflinePackPublicationTransition.MaximumRetiredRevisions)
                {
                    fullHistory.Add(request);
                }
                states.Add(state with { Retired = Array.Empty<OfflinePackRetiredRevision>() });
            }
        }
        cancellationToken.ThrowIfCancellationRequested();
        return new(states.ToArray(), fullHistory);
    }

    public async Task<IReadOnlyList<OfflinePackStorageReservation>> ReadReservationsAsync(CancellationToken cancellationToken)
    {
        BsonDocument? document = await budget.Find(Identity).FirstOrDefaultAsync(cancellationToken);
        if (document is null)
        {
            return Array.Empty<OfflinePackStorageReservation>();
        }
        BsonDocument objects = document["objects"].AsBsonDocument;
        if (objects.Elements.Any(x => !x.Value.IsInt32 && !x.Value.IsInt64)
            || !(document["count"].IsInt32 || document["count"].IsInt64)
            || !(document["bytes"].IsInt32 || document["bytes"].IsInt64)
            || objects.ElementCount > OfflinePackStorageLimits.MaximumObjects
            || document["count"].ToInt64() != objects.ElementCount)
        {
            throw new FormatException("pack_cleanup_budget");
        }
        OfflinePackStorageReservation[] entries = objects.Elements.Select(x => new OfflinePackStorageReservation(x.Name, x.Value.ToInt64())).ToArray();
        if (entries.Any(x => !OfflinePackStorageLimits.IsValid(x.Sha256, x.Length))
            || document["bytes"].ToInt64() != entries.Sum(x => x.Length))
        {
            throw new FormatException("pack_cleanup_budget");
        }
        return entries;
    }

    public async Task<bool> ReleaseAbsentAsync(OfflinePackStorageReservation reservation, CancellationToken cancellationToken)
    {
        if (!OfflinePackStorageLimits.IsValid(reservation.Sha256, reservation.Length))
        {
            return false;
        }
        string field = "objects." + reservation.Sha256;
        FilterDefinition<BsonDocument> filter = Identity & Builders<BsonDocument>.Filter.Eq(field, reservation.Length)
            & Builders<BsonDocument>.Filter.Gte("count", 1) & Builders<BsonDocument>.Filter.Gte("bytes", reservation.Length);
        UpdateDefinition<BsonDocument> update = Builders<BsonDocument>.Update.Unset(field).Inc("count", -1).Inc("bytes", -reservation.Length);
        cancellationToken.ThrowIfCancellationRequested();
        try
        {
            UpdateResult result = await budget.UpdateOneAsync(filter, update, cancellationToken: cancellationToken);
            return result.ModifiedCount == 1;
        }
        catch (Exception)
        {
            throw new OfflinePackUncertainMutationException();
        }
    }
}
