using AmusementPark.Application.Features.OfflinePacks.Models;
using AmusementPark.Application.Features.OfflinePacks.Ports;
using AmusementPark.Application.Features.OfflinePacks.Services;
using MongoDB.Bson;
using MongoDB.Driver;

namespace AmusementPark.Infrastructure.Persistence.Mongo.Repositories;

/// <summary>Read-only independent cache authorization. Not registered in DI.
/// A future maintenance fence must exclude changes to this snapshot until detach
/// finishes, in addition to excluding readers, writers and other maintenance.
/// Missing or invalid authorization never grants permission.</summary>
public sealed class OfflinePackEvictionPermissionReader(IMongoDatabase approvalDatabase) : IOfflinePackEvictionPermissionReader
{
    internal const string CollectionName = "offlinePackEvictionPermissions";
    internal const string SnapshotId = "eviction-v1";
    private readonly IMongoCollection<BsonDocument> permissions = approvalDatabase
        .GetCollection<BsonDocument>(CollectionName)
        .WithReadPreference(ReadPreference.Primary).WithReadConcern(ReadConcern.Majority);

    public async Task<IReadOnlySet<OfflinePackBuildRequest>> ReadPermittedAsync(CancellationToken cancellationToken)
    {
        BsonDocument? snapshot = await permissions.Find(Builders<BsonDocument>.Filter.Eq("_id", SnapshotId))
            .FirstOrDefaultAsync(cancellationToken);
        cancellationToken.ThrowIfCancellationRequested();
        return Decode(snapshot);
    }

    internal static IReadOnlySet<OfflinePackBuildRequest> Decode(BsonDocument? snapshot)
    {
        HashSet<OfflinePackBuildRequest> result = new();
        if (snapshot is null || snapshot.ElementCount != 3
            || !snapshot.TryGetValue("_id", out BsonValue id) || !id.IsString || id.AsString != SnapshotId
            || !snapshot.TryGetValue("enabled", out BsonValue enabled) || !enabled.IsBoolean || !enabled.AsBoolean
            || !snapshot.TryGetValue("revisions", out BsonValue entries) || !entries.IsBsonArray
            || entries.AsBsonArray.Count > OfflinePackCleanupPlanner.MaximumScopes)
        {
            return result;
        }

        HashSet<(string, string, string)> scopes = new();
        foreach (BsonValue entry in entries.AsBsonArray)
        {
            if (!entry.IsBsonDocument || !TryDecodeIdentity(entry.AsBsonDocument, out OfflinePackBuildRequest? request)
                || request is null || !scopes.Add((request.ParkId, request.Locale, request.Tier)) || !result.Add(request))
            {
                return new HashSet<OfflinePackBuildRequest>();
            }
        }
        return result;
    }

    private static bool TryDecodeIdentity(BsonDocument entry, out OfflinePackBuildRequest? request)
    {
        request = null;
        if (entry.ElementCount != 5
            || !entry.TryGetValue("parkId", out BsonValue park) || !park.IsString
            || !entry.TryGetValue("locale", out BsonValue locale) || !locale.IsString
            || !entry.TryGetValue("tier", out BsonValue tier) || !tier.IsString
            || !entry.TryGetValue("revisionId", out BsonValue revision) || !revision.IsString
            || !entry.TryGetValue("revisionSequence", out BsonValue sequence) || !(sequence.IsInt32 || sequence.IsInt64))
        {
            return false;
        }
        OfflinePackBuildRequest candidate = new(park.AsString, revision.AsString, sequence.ToInt64(), locale.AsString, tier.AsString);
        if (!candidate.IsValid())
        {
            return false;
        }
        request = candidate;
        return true;
    }
}
