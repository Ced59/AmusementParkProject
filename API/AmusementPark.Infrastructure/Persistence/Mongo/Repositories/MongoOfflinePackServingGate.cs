using AmusementPark.Application.Features.OfflinePacks.Models;
using AmusementPark.Application.Features.OfflinePacks.Ports;
using AmusementPark.Application.Features.OfflinePacks.Services;
using AmusementPark.Core.Domain.Parks;
using AmusementPark.Infrastructure.Configuration.Mongo;
using AmusementPark.Infrastructure.Persistence.Mongo.Documents.Parks;
using MongoDB.Bson;
using MongoDB.Driver;

namespace AmusementPark.Infrastructure.Persistence.Mongo.Repositories;

/// <summary>Read gate for a frozen epoch. Live writers close it before mutations.
/// Exclusive durable mutex shared with generation/cleanup, no TTL or lock stealing.
/// Neither this class nor a public request can open admission or create approval.
/// The externally controlled source epoch must be closed before any source write.
/// </summary>
public sealed class MongoOfflinePackServingGate : IOfflinePackServingGate
{
    private readonly IMongoCollection<ParkDocument> parks;
    private readonly IMongoCollection<BsonDocument> state;
    private readonly IMongoCollection<BsonDocument> permits;
    private readonly IOfflinePackGenerationLock readers;
    private readonly IOfflinePackGenerationLock mutex;
    private readonly TimeProvider clock;

    public MongoOfflinePackServingGate(IMongoDatabase runtime, IMongoDatabase approval, MongoDbSettings settings,
        IReadOnlyList<string> pilotParkIds, TimeProvider clock)
    {
        if (pilotParkIds.Count is < 1 or > 4
            || pilotParkIds.Distinct(StringComparer.Ordinal).Count() != pilotParkIds.Count
            || pilotParkIds.Any(id => !OfflinePackBuildRequest.IsValidScope(id, "fr", "essential")))
        {
            throw new ArgumentException("Invalid bounded pilot.", nameof(pilotParkIds));
        }
        if (runtime.DatabaseNamespace.DatabaseName == approval.DatabaseNamespace.DatabaseName)
        {
            throw new ArgumentException("Separate approval database required.", nameof(approval));
        }
        PilotParkIds = Array.AsReadOnly(pilotParkIds.OrderBy(x => x, StringComparer.Ordinal).ToArray());
        parks = runtime.GetCollection<ParkDocument>(settings.ParksCollectionName).WithReadPreference(ReadPreference.Primary).WithReadConcern(ReadConcern.Majority);
        state = runtime.GetCollection<BsonDocument>("offlinePackServingState").WithReadPreference(ReadPreference.Primary).WithReadConcern(ReadConcern.Majority);
        permits = approval.GetCollection<BsonDocument>("offlinePackServingPermits").WithReadPreference(ReadPreference.Primary).WithReadConcern(ReadConcern.Majority);
        readers = OfflinePackGenerationLock.Readers(runtime);
        mutex = new OfflinePackGenerationLock(runtime);
        this.clock = clock;
    }

    public IReadOnlyList<string> PilotParkIds { get; }

    public async Task<IAsyncDisposable?> TryEnterAsync(CancellationToken cancellationToken)
    {
        IAsyncDisposable? reader = await readers.TryAcquireAsync(cancellationToken);
        if (reader is null)
        {
            return null;
        }
        IAsyncDisposable? writer = null;
        try
        {
            writer = await mutex.TryAcquireAsync(cancellationToken);
            return writer is null ? null : new OfflinePackReadLockHandle(reader, writer);
        }
        finally
        {
            if (writer is null)
            {
                await reader.DisposeAsync();
            }
        }
    }

    public async Task<bool> IsVisibleAsync(string parkId, CancellationToken cancellationToken) =>
        PilotParkIds.Contains(parkId, StringComparer.Ordinal)
        && await parks.Find(x => x.Id == parkId && x.IsVisible && x.AdminReviewStatus != AdminReviewStatus.NotRelevant)
            .Project(x => x.Id).FirstOrDefaultAsync(cancellationToken) is not null;

    public async Task<OfflinePackServingPermit?> ReadPermitAsync(OfflinePackPublication publication, CancellationToken cancellationToken)
    {
        OfflinePackBuildRequest request = publication.Request;
        if (!PilotParkIds.Contains(request.ParkId, StringComparer.Ordinal)
            || !OfflinePackPublicationTransition.IsValid(publication)
            || !OfflinePackPublicationTransition.HasApprovalBinding(publication)
            || await parks.Find(x => x.Id == request.ParkId && x.IsVisible
                && x.AdminReviewStatus != AdminReviewStatus.NotRelevant && x.Status == ParkStatus.Operating)
                .Project(x => x.Id).FirstOrDefaultAsync(cancellationToken) is null)
        {
            return null;
        }
        BsonDocument? control = await state.Find(Builders<BsonDocument>.Filter.Eq("_id", "pilot-v1"))
            .Project<BsonDocument>(Builders<BsonDocument>.Projection.Include("sourceEpoch").Include("expiresAtUtc")
                .Include("admissionOpen").Include("sourceSnapshotFrozen"))
            .FirstOrDefaultAsync(cancellationToken);
        if (control is null || !MongoOfflinePackSourceWriteFence.TryReadState(control, out long epoch, out bool open)
            || !open || !TryExpiry(control, out DateTimeOffset controlExpiry) || controlExpiry <= clock.GetUtcNow())
        {
            return null;
        }
        // Query equality alone also matches array members. Check every scalar of
        // the independent permit, including the integer types, before admission.
        string scope = $"v1:{request.ParkId}:{request.Locale}:{request.Tier}";
        BsonDocument? permit = await permits.Find(Builders<BsonDocument>.Filter.Eq("_id", scope))
            .Project<BsonDocument>(Builders<BsonDocument>.Projection.Include("expiresAtUtc").Include("approved")
                .Include("sourceEpoch").Include("revisionId").Include("revisionSequence")
                .Include("envelopeSha256").Include("payloadSha256").Include("projectionSha256").Include("approvalStamp"))
            .FirstOrDefaultAsync(cancellationToken);
        if (permit is null || !MatchesPermit(permit, publication, epoch)
            || !TryExpiry(permit, out DateTimeOffset expiry))
        {
            return null;
        }
        DateTimeOffset until = expiry < controlExpiry ? expiry : controlExpiry;
        return until > clock.GetUtcNow() ? new OfflinePackServingPermit(epoch, until) : null;
    }

    private static bool MatchesPermit(BsonDocument permit, OfflinePackPublication publication, long epoch)
    {
        OfflinePackBuildRequest request = publication.Request;
        return permit.TryGetValue("approved", out BsonValue approved) && approved.IsBoolean && approved.AsBoolean
            && ExactInteger(permit, "sourceEpoch", epoch)
            && ExactInteger(permit, "revisionSequence", request.RevisionSequence)
            && ExactString(permit, "_id", $"v1:{request.ParkId}:{request.Locale}:{request.Tier}")
            && ExactString(permit, "revisionId", request.RevisionId)
            && ExactString(permit, "envelopeSha256", publication.Envelope.Sha256)
            && ExactString(permit, "payloadSha256", publication.PayloadSha256)
            && ExactString(permit, "projectionSha256", publication.ProjectionSha256)
            && ExactString(permit, "approvalStamp", publication.ApprovalStamp);
    }

    private static bool ExactString(BsonDocument document, string field, string? expected) =>
        document.TryGetValue(field, out BsonValue value) && value.IsString && value.AsString == expected;

    private static bool ExactInteger(BsonDocument document, string field, long expected) =>
        document.TryGetValue(field, out BsonValue value) && (value.IsInt32 || value.IsInt64) && value.ToInt64() == expected;

    private static bool TryExpiry(BsonDocument document, out DateTimeOffset expiry)
    {
        expiry = default;
        BsonValue value = document.GetValue("expiresAtUtc", BsonNull.Value);
        if (!value.IsBsonDateTime)
        {
            return false;
        }
        expiry = new DateTimeOffset(value.AsBsonDateTime.ToUniversalTime());
        return true;
    }
}
