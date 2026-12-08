using System.Text;
using System.Globalization;
using System.Text.Json;
using System.Text.Json.Serialization;
using System.Text.RegularExpressions;
using AmusementPark.Application.Features.OfflinePacks.Models;
using AmusementPark.Application.Features.OfflinePacks.Ports;
using Apf.Mobile.PackContracts;
using MongoDB.Bson;
using MongoDB.Driver;

namespace AmusementPark.Infrastructure.Persistence.Mongo.Repositories;

/// <summary>Read-only access to an independently administered approval collection.
/// No approval creation or inferred rights. The deployment must enforce separate write privileges.
/// A single current approval per park/locale/tier binds the exact revision and projection.
/// </summary>
public sealed class OfflinePackProjectionApprovalReader : IOfflinePackProjectionApprovalReader
{
    private static readonly Regex Digest = new(@"\A[a-f0-9]{64}\z", RegexOptions.CultureInvariant);
    private static readonly JsonSerializerOptions Wire = new()
    {
        UnmappedMemberHandling = JsonUnmappedMemberHandling.Disallow,
        RespectNullableAnnotations = true, RespectRequiredConstructorParameters = true, MaxDepth = 32
    };
    private readonly IMongoCollection<BsonDocument> approvals;
    private readonly IMongoCollection<BsonDocument> publications;
    private readonly TimeProvider clock;
    private readonly string appVersion;
    private readonly bool clockTrusted;

    public OfflinePackProjectionApprovalReader(IMongoDatabase approvalDatabase, IMongoDatabase publicationDatabase, TimeProvider clock,
        string appVersion, bool clockTrusted = false)
    {
        approvals = approvalDatabase.GetCollection<BsonDocument>("offlinePackApprovals");
        publications = publicationDatabase.GetCollection<BsonDocument>("offlinePackPublications");
        this.clock = clock;
        this.appVersion = appVersion;
        this.clockTrusted = clockTrusted;
    }

    public async Task<OfflinePackProjectionApproval?> ReadAsync(OfflinePackBuildRequest request, CancellationToken cancellationToken)
    {
        if (!clockTrusted || !request.IsValid())
        {
            return null;
        }
        string scope = $"v1:{request.ParkId}:{request.Locale}:{request.Tier}";
        FilterDefinition<BsonDocument> filter = Builders<BsonDocument>.Filter.Eq("_id", scope)
            & Builders<BsonDocument>.Filter.Eq("approved", true)
            & Builders<BsonDocument>.Filter.Eq("revisionId", request.RevisionId)
            & Builders<BsonDocument>.Filter.Eq("revisionSequence", request.RevisionSequence);
        BsonDocument? approval = await approvals.Find(filter)
            .Project<BsonDocument>(Builders<BsonDocument>.Projection.Include("projectionSha256")
                .Include("rightId").Include("manifestTemplateJson").Include("revokedRevisionIds"))
            .FirstOrDefaultAsync(cancellationToken);
        if (approval is null)
        {
            return null;
        }
        BsonDocument? current = await publications.Find(Builders<BsonDocument>.Filter.Eq("_id", scope))
            .Project<BsonDocument>(Builders<BsonDocument>.Projection.Include("current.sequence"))
            .FirstOrDefaultAsync(cancellationToken);
        long highWater = current is null ? 0 : current["current"]["sequence"].ToInt64();
        return Decode(approval, request, clock.GetUtcNow(), highWater, appVersion);
    }

    internal static OfflinePackProjectionApproval? Decode(BsonDocument document, OfflinePackBuildRequest request,
        DateTimeOffset now, long highWater, string appVersion)
    {
        try
        {
            string digest = document["projectionSha256"].AsString;
            string rightId = document["rightId"].AsString;
            string json = document["manifestTemplateJson"].AsString;
            BsonArray revoked = document["revokedRevisionIds"].AsBsonArray;
            if (!Digest.IsMatch(digest) || json.Length > PackContractReader.MaxPayloadBytes
                || Encoding.UTF8.GetByteCount(json) > PackContractReader.MaxPayloadBytes
                || revoked.Count > 128 || highWater < 0 || request.RevisionSequence <= highWater)
            {
                return null;
            }
            HashSet<string> revokedIds = revoked.Select(x => x.AsString).ToHashSet(StringComparer.Ordinal);
            if (revokedIds.Contains(request.RevisionId))
            {
                return null;
            }
            using JsonDocument parsed = JsonDocument.Parse(json, new JsonDocumentOptions { MaxDepth = 32 });
            if (HasDuplicateMembers(parsed.RootElement))
            {
                return null;
            }
            PackManifestV1? template = parsed.RootElement.Deserialize<PackManifestV1>(Wire);
            if (template is null || template.ParkId != request.ParkId || template.RevisionId != request.RevisionId
                || template.RevisionSequence != request.RevisionSequence || template.Locale != request.Locale
                || template.Tier != request.Tier || template.Rights.Count is < 1 or > 128
                || template.Sources.Count is < 1 or > 128
                || !template.Rights.Any(r => r.Id == rightId && r.Offline && r.Transformation))
            {
                return null;
            }
            if (!TryInstant(template.PublishedAtUtc, out DateTimeOffset published)
                || !TryInstant(template.ExpiresAtUtc, out DateTimeOffset expiry) || published > now || expiry <= now
                || template.Rights.Any(r => !TryInstant(r.VerifiedAtUtc, out DateTimeOffset verified)
                    || verified > published || !TryInstant(r.ExpiresAtUtc, out DateTimeOffset rightExpiry) || rightExpiry < expiry))
            {
                return null;
            }
            // Exact dates, source references and full contract are checked after the builder
            // replaces all chunk descriptors/readiness with the actual produced bytes.
            PackValidationContext context = new PackValidationContext(request.ParkId, request.Locale, request.Tier, "android",
                appVersion, now, true, new HashSet<string>(StringComparer.Ordinal) { "catalog" }, highWater, revokedIds);
            return new OfflinePackProjectionApproval(digest, rightId, template, context);
        }
        catch (Exception ex) when (ex is JsonException or FormatException or InvalidCastException
            or KeyNotFoundException or InvalidOperationException or NullReferenceException)
        {
            return null;
        }
    }

    private static bool TryInstant(string value, out DateTimeOffset instant) =>
        DateTimeOffset.TryParseExact(value, "yyyy-MM-dd'T'HH:mm:ss'Z'", CultureInfo.InvariantCulture,
            DateTimeStyles.AssumeUniversal | DateTimeStyles.AdjustToUniversal, out instant);

    private static bool HasDuplicateMembers(JsonElement value)
    {
        if (value.ValueKind == JsonValueKind.Array)
        {
            return value.EnumerateArray().Any(HasDuplicateMembers);
        }
        if (value.ValueKind != JsonValueKind.Object)
        {
            return false;
        }
        HashSet<string> names = new HashSet<string>(StringComparer.Ordinal);
        return value.EnumerateObject().Any(x => !names.Add(x.Name) || HasDuplicateMembers(x.Value));
    }
}
