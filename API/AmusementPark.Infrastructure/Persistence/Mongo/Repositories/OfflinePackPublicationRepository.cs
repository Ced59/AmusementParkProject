using AmusementPark.Application.Features.OfflinePacks.Models;
using AmusementPark.Application.Features.OfflinePacks.Ports;
using AmusementPark.Application.Features.OfflinePacks.Services;
using MongoDB.Bson;
using MongoDB.Driver;

namespace AmusementPark.Infrastructure.Persistence.Mongo.Repositories;

/// <summary>One atomic Mongo document per park/locale/tier. Uses compare-and-swap
/// rather than a multi-document transaction (standalone Mongo supported).
/// No DI registration, indexes other than _id, public readers or deletion in this tranche.</summary>
public sealed class OfflinePackPublicationRepository : IOfflinePackPublicationStore, IOfflinePackCurrentPublicationReader
{
    private readonly IMongoCollection<BsonDocument> collection;

    public OfflinePackPublicationRepository(IMongoDatabase database)
    {
        ArgumentNullException.ThrowIfNull(database);
        collection = database.GetCollection<BsonDocument>("offlinePackPublications")
            .WithWriteConcern(WriteConcern.WMajority);
    }

    /// <summary>Single indexed read of the current pointer only. A pointer is not
    /// serving authorization; callers must requalify visibility, approval, trust,
    /// exact object bytes and a reader fence before exposing any pack.</summary>
    public async Task<OfflinePackPublication?> ReadCurrentAsync(string parkId, string locale, string tier,
        CancellationToken cancellationToken)
    {
        if (!OfflinePackBuildRequest.IsValidScope(parkId, locale, tier))
        {
            return null;
        }
        BsonDocument? document = await collection.Find(Builders<BsonDocument>.Filter.Eq("_id", Scope(parkId, locale, tier)))
            .Project<BsonDocument>(Builders<BsonDocument>.Projection.Include("current"))
            .FirstOrDefaultAsync(cancellationToken);
        if (document is null)
        {
            return null;
        }
        try
        {
            OfflinePackPublication current = DecodePublication(document["current"].AsBsonDocument);
            return current.Request.ParkId == parkId && current.Request.Locale == locale && current.Request.Tier == tier
                && OfflinePackPublicationTransition.IsValid(current)
                && OfflinePackPublicationTransition.HasApprovalBinding(current)
                ? current : null;
        }
        catch (Exception exception) when (exception is FormatException or InvalidCastException
            or KeyNotFoundException or OverflowException)
        {
            return null;
        }
    }

    public async Task<bool> IsCommittedAsync(OfflinePackBuildRequest request, CancellationToken cancellationToken)
    {
        if (!request.IsValid())
        {
            return false;
        }
        BsonDocument? document = await ReadAsync(request, cancellationToken);
        if (document is null)
        {
            return false;
        }
        OfflinePackPublicationState state = Decode(document);
        if (!OfflinePackPublicationTransition.SameScope(state.Current.Request, request))
        {
            return false;
        }
        return state.Current.Request == request && OfflinePackPublicationTransition.HasApprovalBinding(state.Current)
            || state.Previous is OfflinePackPublication previous && previous.Request == request
                && OfflinePackPublicationTransition.HasApprovalBinding(previous)
            || state.Retired.Any(x => x.WasApproved && x.RevisionId == request.RevisionId
                && x.RevisionSequence == request.RevisionSequence);
    }

    public async Task<bool> TryCommitAsync(OfflinePackPublication publication, CancellationToken cancellationToken)
    {
        if (!OfflinePackPublicationTransition.IsValid(publication))
        {
            return false;
        }
        OfflinePackBuildRequest request = publication.Request;
        BsonDocument? current = await ReadAsync(request, cancellationToken);
        OfflinePackPublicationState? state = current is null ? null : Decode(current);
        OfflinePackPublicationState? next = OfflinePackPublicationTransition.Next(state, publication);
        if (next is null)
        {
            return false;
        }
        if (ReferenceEquals(state, next))
        {
            return true;
        }

        BsonDocument replacement = Encode(Scope(request), next);
        if (current is null)
        {
            try
            {
                await collection.InsertOneAsync(replacement, cancellationToken: cancellationToken);
                return true;
            }
            catch (MongoWriteException exception) when (exception.WriteError?.Category == ServerErrorCategory.DuplicateKey)
            {
                return false; // Concurrent first publication: durable retry reloads state.
            }
        }

        // Match the exact previously read pointer. A losing writer never overwrites a
        // newer revision; cancellation after a successful write is safe to replay.
        FilterDefinition<BsonDocument> filter = Builders<BsonDocument>.Filter.Eq("_id", Scope(request))
            & Builders<BsonDocument>.Filter.Eq("current", current["current"])
            & Builders<BsonDocument>.Filter.Eq("previous", current["previous"])
            & (current.Contains("retired") ? Builders<BsonDocument>.Filter.Eq("retired", current["retired"])
                : Builders<BsonDocument>.Filter.Exists("retired", false));
        ReplaceOneResult result = await collection.ReplaceOneAsync(filter, replacement,
            new ReplaceOptions { IsUpsert = false }, cancellationToken);
        return result.MatchedCount == 1;
    }

    private Task<BsonDocument?> ReadAsync(OfflinePackBuildRequest request, CancellationToken cancellationToken) =>
        collection.Find(Builders<BsonDocument>.Filter.Eq("_id", Scope(request)))
            .FirstOrDefaultAsync(cancellationToken)!;

    private static string Scope(OfflinePackBuildRequest request) =>
        Scope(request.ParkId, request.Locale, request.Tier);

    private static string Scope(string parkId, string locale, string tier) =>
        $"v1:{parkId}:{locale}:{tier}";

    private static BsonDocument Encode(string id, OfflinePackPublicationState state) => new()
    {
        { "_id", id }, { "current", EncodePublication(state.Current) },
        { "previous", state.Previous is null ? (BsonValue)BsonNull.Value : EncodePublication(state.Previous) },
        { "retired", new BsonArray(state.Retired.Select(x => new BsonDocument
            { { "revisionId", x.RevisionId }, { "sequence", x.RevisionSequence }, { "wasApproved", x.WasApproved } })) }
    };

    private static BsonDocument EncodePublication(OfflinePackPublication value) => new()
    {
        { "parkId", value.Request.ParkId }, { "revisionId", value.Request.RevisionId },
        { "sequence", value.Request.RevisionSequence }, { "locale", value.Request.Locale },
        { "tier", value.Request.Tier }, { "catalog", EncodeObject(value.Catalog) },
        { "envelope", EncodeObject(value.Envelope) }, { "payloadSha256", value.PayloadSha256 },
        { "projectionSha256", value.ProjectionSha256 is null ? BsonNull.Value : new BsonString(value.ProjectionSha256) },
        { "approvalStamp", value.ApprovalStamp is null ? BsonNull.Value : new BsonString(value.ApprovalStamp) },
        { "additionalChunks", new BsonArray(value.AdditionalChunks.OrderBy(x => x.Path, StringComparer.Ordinal)
            .Select(x => new BsonDocument { { "path", x.Path }, { "object", EncodeObject(x.Object) } })) }
    };

    private static BsonDocument EncodeObject(OfflinePackObjectReference value) => new()
    {
        { "key", value.Key }, { "sha256", value.Sha256 }, { "length", value.Length }
    };

    internal static OfflinePackPublicationState Decode(BsonDocument document)
    {
        BsonArray retired = document.GetValue("retired", new BsonArray()).AsBsonArray;
        if (retired.Count > OfflinePackPublicationTransition.MaximumRetiredRevisions)
        {
            throw new FormatException("pack_retired_history");
        }
        OfflinePackPublicationState state = new(DecodePublication(document["current"].AsBsonDocument),
            document["previous"].IsBsonNull ? null : DecodePublication(document["previous"].AsBsonDocument))
        {
            Retired = retired.Select(x =>
            {
                BsonDocument entry = x.AsBsonDocument;
                return new OfflinePackRetiredRevision(entry["revisionId"].AsString,
                    entry["sequence"].AsInt64, entry["wasApproved"].AsBoolean);
            }).ToArray()
        };
        if (!OfflinePackPublicationTransition.IsValidState(state))
        {
            throw new FormatException("pack_publication_state");
        }
        return state;
    }

    private static OfflinePackPublication DecodePublication(BsonDocument document) => new(
        new OfflinePackBuildRequest(document["parkId"].AsString, document["revisionId"].AsString,
            document["sequence"].AsInt64, document["locale"].AsString, document["tier"].AsString),
        DecodeObject(document["catalog"].AsBsonDocument), DecodeObject(document["envelope"].AsBsonDocument),
        document["payloadSha256"].AsString)
    {
        ProjectionSha256 = ReadOptionalDigest(document, "projectionSha256"),
        ApprovalStamp = ReadOptionalDigest(document, "approvalStamp"),
        AdditionalChunks = document.GetValue("additionalChunks", new BsonArray()).AsBsonArray.Select(x =>
            new OfflinePackPublishedChunk(x.AsBsonDocument["path"].AsString,
                DecodeObject(x.AsBsonDocument["object"].AsBsonDocument))).ToArray()
    };

    private static string? ReadOptionalDigest(BsonDocument document, string field)
    {
        BsonValue value = document.GetValue(field, BsonNull.Value);
        return value.IsString ? value.AsString : null;
    }

    private static OfflinePackObjectReference DecodeObject(BsonDocument document) => new(
        document["key"].AsString, document["sha256"].AsString, document["length"].AsInt64);
}
