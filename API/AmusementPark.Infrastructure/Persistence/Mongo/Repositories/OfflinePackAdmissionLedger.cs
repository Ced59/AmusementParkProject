using System.Text.Json;
using System.Text.Json.Serialization;
using System.Text.RegularExpressions;
using AmusementPark.Application.Features.BackgroundJobs.Models;
using AmusementPark.Application.Features.OfflinePacks.Models;
using AmusementPark.Application.Features.OfflinePacks.Ports;
using AmusementPark.Application.Features.OfflinePacks.Services;
using AmusementPark.Infrastructure.Configuration.Mongo;
using AmusementPark.Infrastructure.Persistence.Mongo.Documents.BackgroundJobs;
using MongoDB.Bson;
using MongoDB.Driver;

namespace AmusementPark.Infrastructure.Persistence.Mongo.Repositories;

/// <summary>Global, persistent cap on outstanding generation reservations. Successful slots
/// are recyclable only with exact durable publication or terminal-job proof under the generation mutex.
/// No TTL or release based on a missing job. Quota cannot be increased by request parameters.</summary>
public sealed class OfflinePackAdmissionLedger : IOfflinePackAdmissionLedger
{
    public const int MaximumPilotReservations = 32;
    private const string LedgerId = "pilot-v1";
    private static readonly Regex KeyPattern = new(@"\Aoffline-pack:v1:[a-f0-9]{64}\z", RegexOptions.CultureInvariant);
    private static readonly JsonSerializerOptions Wire = new()
    {
        UnmappedMemberHandling = JsonUnmappedMemberHandling.Disallow,
        RespectRequiredConstructorParameters = true,
        MaxDepth = 8
    };
    private readonly IMongoCollection<BsonDocument> collection;
    private readonly IMongoCollection<DurableBackgroundJobDocument> jobs;
    private readonly OfflinePackPublicationRepository publications;

    public OfflinePackAdmissionLedger(IMongoDatabase database, MongoDbSettings? settings = null)
    {
        collection = database.GetCollection<BsonDocument>("offlinePackAdmission")
            .WithWriteConcern(WriteConcern.WMajority);
        publications = new OfflinePackPublicationRepository(database);
        jobs = database.GetCollection<DurableBackgroundJobDocument>(
            (settings ?? new MongoDbSettings()).DurableBackgroundJobsCollectionName)
            .WithReadPreference(ReadPreference.Primary);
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
                    { "_id", LedgerId }, { "keys", new BsonArray { key } }, { "count", 1 },
                    { "unconfirmed", new BsonDocument(JournalField(key), JsonSerializer.Serialize(request)) }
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
        UpdateDefinition<BsonDocument> update = Builders<BsonDocument>.Update.AddToSet("keys", key).Inc("count", 1)
            .Set("unconfirmed." + JournalField(key), JsonSerializer.Serialize(request));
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
        BsonArray keys = ReadValidatedKeys(document);
        string key = request.IdempotencyKey;
        if (!keys.Contains(new BsonString(key)))
        {
            return true;
        }
        return await RemoveExactAsync(keys, new HashSet<string>(StringComparer.Ordinal) { key }, cancellationToken);
    }

    public async Task<int> ReconcileTerminalAsync(CancellationToken cancellationToken)
    {
        // Caller holds the same mutex used by admission and actual generation.
        // Query all exact jobs for the bounded ledger, including active jobs, so
        // duplicate or inconsistent identities cannot authorize a release.
        BsonDocument? document = await collection.Find(Builders<BsonDocument>.Filter.Eq("_id", LedgerId))
            .FirstOrDefaultAsync(cancellationToken);
        if (document is null)
        {
            return 0;
        }
        BsonArray keys = ReadValidatedKeys(document);
        if (keys.Count == 0)
        {
            return 0;
        }
        string[] requested = keys.Select(x => x.AsString).ToArray();
        List<DurableBackgroundJobDocument> found = await jobs.Find(
            Builders<DurableBackgroundJobDocument>.Filter.Eq(x => x.Kind, OfflinePackGenerationJobHandler.Kind)
            & Builders<DurableBackgroundJobDocument>.Filter.In(x => x.IdempotencyKey, requested))
            .Limit(MaximumPilotReservations + 1).ToListAsync(cancellationToken);
        if (found.Count > keys.Count || found.Any(x => x.IdempotencyKey is null)
            || found.Select(x => x.IdempotencyKey).Distinct(StringComparer.Ordinal).Count() != found.Count)
        {
            throw new InvalidOperationException("pack_admission_jobs");
        }
        HashSet<string> released = new(StringComparer.Ordinal);
        foreach (DurableBackgroundJobDocument job in found)
        {
            cancellationToken.ThrowIfCancellationRequested();
            OfflinePackBuildRequest? request = ReadTerminalRequest(job);
            if (request is null || !requested.Contains(request.IdempotencyKey, StringComparer.Ordinal))
            {
                continue;
            }
            if (job.Status == DurableBackgroundJobStatus.Succeeded
                && !await publications.IsCommittedAsync(request, cancellationToken))
            {
                continue;
            }
            released.Add(request.IdempotencyKey);
        }
        if (released.Count == 0)
        {
            return 0;
        }
        if (!await RemoveExactAsync(keys, released, cancellationToken))
        {
            throw new InvalidOperationException("pack_admission_recovery_conflict");
        }
        return released.Count;
    }

    public async Task<IReadOnlyList<OfflinePackBuildRequest>> ReadUnconfirmedAsync(CancellationToken cancellationToken)
    {
        BsonDocument? document = await collection.Find(Builders<BsonDocument>.Filter.Eq("_id", LedgerId))
            .FirstOrDefaultAsync(cancellationToken);
        if (document is null)
        {
            return Array.Empty<OfflinePackBuildRequest>();
        }
        return ReadJournal(document, ReadValidatedKeys(document)).Values.ToArray();
    }

    public async Task<bool> ConfirmEnqueuedAsync(OfflinePackBuildRequest request, CancellationToken cancellationToken)
    {
        if (!request.IsValid())
        {
            return false;
        }
        FilterDefinition<BsonDocument> identity = Builders<BsonDocument>.Filter.Eq("_id", LedgerId);
        BsonDocument? document = await collection.Find(identity).FirstOrDefaultAsync(cancellationToken);
        if (document is null)
        {
            return false;
        }
        BsonArray keys = ReadValidatedKeys(document);
        string key = request.IdempotencyKey;
        if (!keys.Contains(new BsonString(key)))
        {
            return false;
        }
        Dictionary<string, OfflinePackBuildRequest> journal = ReadJournal(document, keys);
        string field = JournalField(key);
        if (!journal.TryGetValue(field, out OfflinePackBuildRequest? pending))
        {
            return true; // legacy or already confirmed; no journal is invented
        }
        if (pending != request)
        {
            return false;
        }
        List<DurableBackgroundJobDocument> found = await jobs.Find(
            Builders<DurableBackgroundJobDocument>.Filter.Eq(x => x.Kind, OfflinePackGenerationJobHandler.Kind)
            & Builders<DurableBackgroundJobDocument>.Filter.Eq(x => x.IdempotencyKey, key))
            .Limit(2).ToListAsync(cancellationToken);
        if (found.Count != 1 || ReadExactRequest(found[0]) != request)
        {
            return false;
        }
        string path = "unconfirmed." + field;
        FilterDefinition<BsonDocument> filter = identity
            & Builders<BsonDocument>.Filter.Eq("keys", keys)
            & Builders<BsonDocument>.Filter.Eq("count", keys.Count)
            & Builders<BsonDocument>.Filter.Eq(path, document["unconfirmed"][field]);
        UpdateResult result = await collection.UpdateOneAsync(filter,
            Builders<BsonDocument>.Update.Unset(path), cancellationToken: cancellationToken);
        return result.ModifiedCount == 1;
    }

    private static string JournalField(string key) => key["offline-pack:v1:".Length..];

    private static Dictionary<string, OfflinePackBuildRequest> ReadJournal(BsonDocument document, BsonArray keys)
    {
        Dictionary<string, OfflinePackBuildRequest> result = new(StringComparer.Ordinal);
        if (!document.TryGetValue("unconfirmed", out BsonValue raw))
        {
            return result;
        }
        if (!raw.IsBsonDocument || raw.AsBsonDocument.ElementCount > keys.Count)
        {
            throw new InvalidOperationException("pack_admission_journal");
        }
        foreach (BsonElement entry in raw.AsBsonDocument.Elements)
        {
            OfflinePackBuildRequest? request = entry.Value.IsString ? DecodeRequest(entry.Value.AsString) : null;
            if (request is null || JournalField(request.IdempotencyKey) != entry.Name
                || !keys.Contains(new BsonString(request.IdempotencyKey)) || !result.TryAdd(entry.Name, request))
            {
                throw new InvalidOperationException("pack_admission_journal");
            }
        }
        return result;
    }

    internal static OfflinePackBuildRequest? ReadTerminalRequest(DurableBackgroundJobDocument job)
    {
        if (job.Status is not (DurableBackgroundJobStatus.DeadLetter or DurableBackgroundJobStatus.Cancelled
                or DurableBackgroundJobStatus.Succeeded)
            || job.CompletedAtUtc is null || job.LeaseOwner is not null || job.LeaseToken is not null
            || job.LeaseExpiresAtUtc is not null)
        {
            return null;
        }
        return ReadExactRequest(job);
    }

    private static OfflinePackBuildRequest? ReadExactRequest(DurableBackgroundJobDocument job)
    {
        if (job.Kind != OfflinePackGenerationJobHandler.Kind || job.PayloadVersion != OfflinePackGenerationJobHandler.PayloadVersion
            || job.NaturalKey is not null || job.RequestedRevision is not null || job.ProcessedRevision is not null)
        {
            return null;
        }
        OfflinePackBuildRequest? request = DecodeRequest(job.PayloadJson);
        return request is not null && request.IdempotencyKey == job.IdempotencyKey ? request : null;
    }

    private static OfflinePackBuildRequest? DecodeRequest(string json)
    {
        if (json.Length > 2048)
        {
            return null;
        }
        try
        {
            using JsonDocument document = JsonDocument.Parse(json, new JsonDocumentOptions { MaxDepth = 8 });
            JsonElement value = document.RootElement;
            if (value.ValueKind != JsonValueKind.Object || value.EnumerateObject().Count() != 5
                || value.EnumerateObject().Select(x => x.Name).Distinct(StringComparer.Ordinal).Count() != 5)
            {
                return null;
            }
            OfflinePackBuildRequest? request = value.Deserialize<OfflinePackBuildRequest>(Wire);
            return request is not null && request.IsValid() ? request : null;
        }
        catch (JsonException)
        {
            return null;
        }
    }

    private static BsonArray ReadValidatedKeys(BsonDocument document)
    {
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
        return keys;
    }

    private async Task<bool> RemoveExactAsync(BsonArray keys, IReadOnlySet<string> released, CancellationToken cancellationToken)
    {
        BsonArray remaining = new(keys.Where(x => !released.Contains(x.AsString)));
        FilterDefinition<BsonDocument> filter = Builders<BsonDocument>.Filter.Eq("_id", LedgerId)
            & Builders<BsonDocument>.Filter.Eq("count", keys.Count)
            & Builders<BsonDocument>.Filter.Eq("keys", keys);
        UpdateDefinition<BsonDocument> update = Builders<BsonDocument>.Update.Set("keys", remaining).Set("count", remaining.Count);
        foreach (string key in released)
        {
            update = update.Unset("unconfirmed." + JournalField(key));
        }
        UpdateResult result = await collection.UpdateOneAsync(filter, update, cancellationToken: cancellationToken);
        return result.ModifiedCount == 1;
    }
}
