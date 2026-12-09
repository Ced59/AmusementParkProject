using AmusementPark.Application.Features.OfflinePacks.Models;
using AmusementPark.Application.Features.OfflinePacks.Ports;
using AmusementPark.Application.Features.OfflinePacks.Services;
using AmusementPark.Core.Domain.Parks;
using AmusementPark.Infrastructure.Configuration.Mongo;
using AmusementPark.Infrastructure.Persistence.Mongo.Documents.Parks;
using MongoDB.Bson;
using MongoDB.Driver;

namespace AmusementPark.Infrastructure.Persistence.Mongo.Repositories;

/// <summary>Read gate for a separately isolated, frozen staging source only.
/// Exclusive durable mutex shared with generation/cleanup, no TTL or lock stealing.
/// Neither this class nor a public request can open admission or create approval.
/// The externally controlled source epoch must be closed before any source write.
/// </summary>
public sealed class MongoOfflinePackServingGate : IOfflinePackServingGate
{
    private readonly IMongoCollection<ParkDocument> parks;
    private readonly IMongoCollection<BsonDocument> state;
    private readonly IMongoCollection<BsonDocument> permits;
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
        parks = runtime.GetCollection<ParkDocument>(settings.ParksCollectionName).WithReadPreference(ReadPreference.Primary);
        state = runtime.GetCollection<BsonDocument>("offlinePackServingState").WithReadPreference(ReadPreference.Primary);
        permits = approval.GetCollection<BsonDocument>("offlinePackServingPermits").WithReadPreference(ReadPreference.Primary);
        mutex = new OfflinePackGenerationLock(runtime);
        this.clock = clock;
    }

    public IReadOnlyList<string> PilotParkIds { get; }

    public Task<IAsyncDisposable?> TryEnterAsync(CancellationToken cancellationToken) =>
        mutex.TryAcquireAsync(cancellationToken);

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
        BsonDocument? control = await state.Find(Builders<BsonDocument>.Filter.Eq("_id", "pilot-v1")
            & Builders<BsonDocument>.Filter.Eq("admissionOpen", true)
            & Builders<BsonDocument>.Filter.Eq("sourceSnapshotFrozen", true))
            .Project<BsonDocument>(Builders<BsonDocument>.Projection.Include("sourceEpoch").Include("expiresAtUtc"))
            .FirstOrDefaultAsync(cancellationToken);
        if (control is null || !TryEpoch(control, out long epoch) || !TryExpiry(control, out DateTimeOffset controlExpiry)
            || controlExpiry <= clock.GetUtcNow())
        {
            return null;
        }
        string scope = $"v1:{request.ParkId}:{request.Locale}:{request.Tier}";
        FilterDefinition<BsonDocument> filter = Builders<BsonDocument>.Filter.Eq("_id", scope)
            & Builders<BsonDocument>.Filter.Eq("approved", true)
            & Builders<BsonDocument>.Filter.Eq("sourceEpoch", epoch)
            & Builders<BsonDocument>.Filter.Eq("revisionId", request.RevisionId)
            & Builders<BsonDocument>.Filter.Eq("revisionSequence", request.RevisionSequence)
            & Builders<BsonDocument>.Filter.Eq("envelopeSha256", publication.Envelope.Sha256)
            & Builders<BsonDocument>.Filter.Eq("payloadSha256", publication.PayloadSha256)
            & Builders<BsonDocument>.Filter.Eq("projectionSha256", publication.ProjectionSha256)
            & Builders<BsonDocument>.Filter.Eq("approvalStamp", publication.ApprovalStamp);
        BsonDocument? permit = await permits.Find(filter)
            .Project<BsonDocument>(Builders<BsonDocument>.Projection.Include("expiresAtUtc"))
            .FirstOrDefaultAsync(cancellationToken);
        if (permit is null || !TryExpiry(permit, out DateTimeOffset expiry) || expiry <= clock.GetUtcNow())
        {
            return null;
        }
        return new OfflinePackServingPermit(epoch, expiry < controlExpiry ? expiry : controlExpiry);
    }

    private static bool TryEpoch(BsonDocument document, out long epoch)
    {
        epoch = 0;
        BsonValue value = document.GetValue("sourceEpoch", BsonNull.Value);
        if (!value.IsInt64 && !value.IsInt32)
        {
            return false;
        }
        epoch = value.ToInt64();
        return epoch > 0;
    }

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
