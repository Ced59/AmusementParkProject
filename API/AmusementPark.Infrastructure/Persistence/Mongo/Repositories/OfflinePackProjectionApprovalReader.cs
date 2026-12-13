using System.Text;
using System.Globalization;
using System.Text.Json;
using System.Text.Json.Serialization;
using System.Text.RegularExpressions;
using AmusementPark.Application.Features.OfflinePacks.Models;
using AmusementPark.Application.Features.OfflinePacks.Ports;
using AmusementPark.Application.Features.OfflinePacks.Services;
using Apf.Mobile.PackContracts;
using MongoDB.Bson;
using MongoDB.Driver;

namespace AmusementPark.Infrastructure.Persistence.Mongo.Repositories;

/// <summary>Read-only access to an independently administered approval collection.
/// No approval creation or inferred rights. The deployment must enforce separate write privileges.
/// A single current approval per park/locale/tier binds the exact revision and projection.
/// </summary>
public sealed class OfflinePackProjectionApprovalReader : IOfflinePackProjectionApprovalReader, IOfflinePackCurrentApprovalReader, IOfflinePackDemandApprovalReader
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
        approvals = approvalDatabase.GetCollection<BsonDocument>("offlinePackApprovals").WithReadPreference(ReadPreference.Primary);
        publications = publicationDatabase.GetCollection<BsonDocument>("offlinePackPublications").WithReadPreference(ReadPreference.Primary);
        this.clock = clock;
        this.appVersion = appVersion;
        this.clockTrusted = clockTrusted;
    }

    public async Task<OfflinePackBuildRequest?> ReadNextApprovedRequestAsync(
        OfflinePackDemandRequest scope, CancellationToken cancellationToken)
    {
        if (!clockTrusted || !scope.IsValid())
        {
            return null;
        }
        string id = $"v1:{scope.ParkId}:{scope.Locale}:{scope.Tier}";
        BsonDocument? identity = await approvals.Find(Builders<BsonDocument>.Filter.Eq("_id", id)
            & Builders<BsonDocument>.Filter.Eq("approved", true))
            .Project<BsonDocument>(Builders<BsonDocument>.Projection.Include("approved")
                .Include("revisionId").Include("revisionSequence"))
            .FirstOrDefaultAsync(cancellationToken);
        OfflinePackBuildRequest? request = identity is null ? null : DecodeDemandIdentity(identity, scope);
        // ReadAsync binds the exact revision again and verifies high-water,
        // projection, rights, expiry and withdrawals. A concurrent change fails closed.
        return request is not null && await ReadAsync(request, cancellationToken) is not null ? request : null;
    }

    internal static OfflinePackBuildRequest? DecodeDemandIdentity(BsonDocument document, OfflinePackDemandRequest scope)
    {
        if (!scope.IsValid()
            || !document.TryGetValue("_id", out BsonValue id) || !id.IsString
            || id.AsString != $"v1:{scope.ParkId}:{scope.Locale}:{scope.Tier}"
            || !document.TryGetValue("approved", out BsonValue approved) || !approved.IsBoolean || !approved.AsBoolean
            || !document.TryGetValue("revisionId", out BsonValue revision) || !revision.IsString
            || !document.TryGetValue("revisionSequence", out BsonValue sequence) || !(sequence.IsInt64 || sequence.IsInt32))
        {
            return null;
        }
        OfflinePackBuildRequest request = new(scope.ParkId, revision.AsString, sequence.ToInt64(), scope.Locale, scope.Tier);
        return request.IsValid() ? request : null;
    }

    public async Task<OfflinePackProjectionApproval?> ReadAsync(OfflinePackBuildRequest request, CancellationToken cancellationToken)
    {
        if (!clockTrusted || !request.IsValid())
        {
            return null;
        }
        string scope = $"v1:{request.ParkId}:{request.Locale}:{request.Tier}";
        BsonDocument? approval = await ReadApprovalDocumentAsync(request, scope, cancellationToken);
        if (approval is null)
        {
            return null;
        }
        // One indexed lookup, only on the generation path. Validate the entire bounded
        // ledger to reject reuse before building or uploading bytes, including detached scopes.
        BsonDocument? current = await publications.Find(Builders<BsonDocument>.Filter.Eq("_id", scope))
            .FirstOrDefaultAsync(cancellationToken);
        return TryReadGenerationHighWater(current, request, out long highWater)
            ? Decode(approval, request, clock.GetUtcNow(), highWater, appVersion) : null;
    }

    internal static bool TryReadGenerationHighWater(BsonDocument? document, OfflinePackBuildRequest request, out long highWater)
    {
        highWater = 0;
        if (!request.IsValid())
        {
            return false;
        }
        if (document is null)
        {
            return true;
        }
        try
        {
            if (!document.TryGetValue("_id", out BsonValue id) || !id.IsString
                || id.AsString != $"v1:{request.ParkId}:{request.Locale}:{request.Tier}")
            {
                return false;
            }
            if (document.Contains("detached"))
            {
                OfflinePackDetachedPublication detached = OfflinePackPublicationRepository.DecodeDetached(document);
                highWater = detached.LastRequest.RevisionSequence;
                return OfflinePackPublicationTransition.SameScope(detached.LastRequest, request)
                    && request.RevisionSequence > highWater
                    && !detached.Retired.Any(x => x.RevisionId == request.RevisionId);
            }
            OfflinePackPublicationState state = OfflinePackPublicationRepository.Decode(document);
            highWater = state.Current.Request.RevisionSequence;
            return OfflinePackPublicationTransition.SameScope(state.Current.Request, request)
                && request.RevisionSequence > highWater
                && request.RevisionId != state.Current.Request.RevisionId
                && request.RevisionId != state.Previous?.Request.RevisionId
                && !state.Retired.Any(x => x.RevisionId == request.RevisionId)
                && state.Retired.Count + (state.Previous is null ? 1 : 2)
                    <= OfflinePackPublicationTransition.MaximumRetiredRevisions;
        }
        catch (Exception ex) when (ex is FormatException or InvalidCastException or KeyNotFoundException
            or InvalidOperationException or OverflowException)
        {
            return false;
        }
    }

    public async Task<OfflinePackProjectionApproval?> ReadForCurrentAsync(OfflinePackPublication expected, CancellationToken cancellationToken)
    {
        if (!clockTrusted || !OfflinePackPublicationTransition.IsValid(expected)
            || !OfflinePackPublicationTransition.HasApprovalBinding(expected))
        {
            return null;
        }
        OfflinePackBuildRequest request = expected.Request;
        string scope = $"v1:{request.ParkId}:{request.Locale}:{request.Tier}";
        BsonDocument? document = await ReadApprovalDocumentAsync(request, scope, cancellationToken);
        if (document is null)
        {
            return null;
        }
        // Match only the current pointer, never previous. This is a bounded indexed lookup.
        FilterDefinition<BsonDocument> currentFilter = Builders<BsonDocument>.Filter.Eq("_id", scope)
            & Builders<BsonDocument>.Filter.Exists("detached", false)
            & Builders<BsonDocument>.Filter.Eq("current.parkId", request.ParkId)
            & Builders<BsonDocument>.Filter.Eq("current.locale", request.Locale)
            & Builders<BsonDocument>.Filter.Eq("current.tier", request.Tier)
            & Builders<BsonDocument>.Filter.Eq("current.revisionId", request.RevisionId)
            & Builders<BsonDocument>.Filter.Eq("current.sequence", request.RevisionSequence)
            & Builders<BsonDocument>.Filter.Eq("current.envelope.sha256", expected.Envelope.Sha256)
            & Builders<BsonDocument>.Filter.Eq("current.payloadSha256", expected.PayloadSha256)
            & Builders<BsonDocument>.Filter.Eq("current.projectionSha256", expected.ProjectionSha256)
            & Builders<BsonDocument>.Filter.Eq("current.approvalStamp", expected.ApprovalStamp);
        BsonDocument? current = await publications.Find(currentFilter)
            .Project<BsonDocument>(Builders<BsonDocument>.Projection.Include("_id"))
            .FirstOrDefaultAsync(cancellationToken);
        if (current is null)
        {
            return null;
        }
        // The generation gate rejects <= highWater. For validating this exact current
        // publication, use the prior sequence only within the contract validation context.
        // This is NOT a mobile anti-rollback reset or permission to serve a previous pointer.
        OfflinePackProjectionApproval? approval = Decode(document, request, clock.GetUtcNow(),
            request.RevisionSequence - 1, appVersion);
        return approval is not null && approval.ProjectionSha256 == expected.ProjectionSha256
            && QualifiedOfflinePackSource.ComputeApprovalStamp(approval) == expected.ApprovalStamp
            ? approval : null;
    }

    private async Task<BsonDocument?> ReadApprovalDocumentAsync(OfflinePackBuildRequest request, string scope, CancellationToken cancellationToken)
    {
        FilterDefinition<BsonDocument> filter = Builders<BsonDocument>.Filter.Eq("_id", scope)
            & Builders<BsonDocument>.Filter.Eq("approved", true)
            & Builders<BsonDocument>.Filter.Eq("revisionId", request.RevisionId)
            & Builders<BsonDocument>.Filter.Eq("revisionSequence", request.RevisionSequence);
        return await approvals.Find(filter)
            .Project<BsonDocument>(Builders<BsonDocument>.Projection.Include("projectionSha256")
                .Include("rightId").Include("manifestTemplateJson").Include("revokedRevisionIds"))
            .FirstOrDefaultAsync(cancellationToken);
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
