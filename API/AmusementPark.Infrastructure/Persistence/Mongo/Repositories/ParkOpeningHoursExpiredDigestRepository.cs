using System.Globalization;
using AmusementPark.Application.Features.ParkOpeningHours.Ports;
using AmusementPark.Infrastructure.Configuration.Mongo;
using AmusementPark.Infrastructure.Persistence.Mongo.Documents.ParkOpeningHours;
using MongoDB.Driver;

namespace AmusementPark.Infrastructure.Persistence.Mongo.Repositories;

public sealed class ParkOpeningHoursExpiredDigestRepository : IParkOpeningHoursExpiredDigestRepository
{
    public const int MaximumRetainedDigests = 52;

    private readonly IMongoCollection<ParkOpeningHoursExpiredDigestDocument> collection;

    public ParkOpeningHoursExpiredDigestRepository(IMongoDatabase database, MongoDbSettings settings)
        : this(database, settings.ParkOpeningHoursExpiredDigestsCollectionName)
    {
    }

    internal ParkOpeningHoursExpiredDigestRepository(IMongoDatabase database, string collectionName)
    {
        this.collection = database.GetCollection<ParkOpeningHoursExpiredDigestDocument>(collectionName);
    }

    public async Task<DateTime?> GetLatestSentAtUtcAsync(CancellationToken cancellationToken)
    {
        ParkOpeningHoursExpiredDigestDocument? latest = await this.collection
            .Find(FilterDefinition<ParkOpeningHoursExpiredDigestDocument>.Empty)
            .SortByDescending(static document => document.SentAtUtc)
            .Limit(1)
            .FirstOrDefaultAsync(cancellationToken);

        return latest?.SentAtUtc;
    }

    public async Task<bool> HasAnySendWithParksWithoutDatedHoursSectionAsync(CancellationToken cancellationToken)
    {
        // The marker is the raw presence of the element in the stored document:
        // sends predating the 6.2.1 fix do not carry it, every later send does.
        FilterDefinition<ParkOpeningHoursExpiredDigestDocument> filter = Builders<ParkOpeningHoursExpiredDigestDocument>.Filter
            .Exists("parksWithoutDatedHours");
        long count = await this.collection.CountDocumentsAsync(filter, new CountOptions { Limit = 1 }, cancellationToken);
        return count > 0;
    }

    public async Task RecordSentAsync(ParkOpeningHoursExpiredDigest digest, CancellationToken cancellationToken)
    {
        ArgumentNullException.ThrowIfNull(digest);

        ParkOpeningHoursExpiredDigestDocument document = new ParkOpeningHoursExpiredDigestDocument
        {
            SentAtUtc = digest.SentAtUtc,
            ParkCount = digest.Parks.Count,
            Parks = digest.Parks.Select(ToDocument).ToList(),
            ParksWithoutDatedHours = digest.ParksWithoutDatedHours.Select(ToDocument).ToList(),
        };
        await this.collection.InsertOneAsync(document, new InsertOneOptions(), cancellationToken);
        await this.PurgeOldestBeyondRetentionAsync(cancellationToken);
    }

    private async Task PurgeOldestBeyondRetentionAsync(CancellationToken cancellationToken)
    {
        long count = await this.collection.CountDocumentsAsync(
            FilterDefinition<ParkOpeningHoursExpiredDigestDocument>.Empty,
            new CountOptions(),
            cancellationToken);
        if (count <= MaximumRetainedDigests)
        {
            return;
        }

        int excess = (int)(count - MaximumRetainedDigests);
        List<string> oldestIds = await this.collection
            .Find(FilterDefinition<ParkOpeningHoursExpiredDigestDocument>.Empty)
            .SortBy(static document => document.SentAtUtc)
            .Limit(excess)
            .Project(static document => document.Id!)
            .ToListAsync(cancellationToken);
        if (oldestIds.Count == 0)
        {
            return;
        }

        FilterDefinition<ParkOpeningHoursExpiredDigestDocument> filter = Builders<ParkOpeningHoursExpiredDigestDocument>.Filter.In(
            static document => document.Id,
            oldestIds);
        await this.collection.DeleteManyAsync(filter, cancellationToken);
    }

    private static ParkOpeningHoursExpiredDigestParkDocument ToDocument(ParkOpeningHoursExpiredDigestEntry entry)
    {
        return new ParkOpeningHoursExpiredDigestParkDocument
        {
            ParkId = entry.ParkId,
            ParkName = entry.ParkName,
            CountryCode = entry.CountryCode,
            LastDate = entry.LastDate.ToString("yyyy-MM-dd", CultureInfo.InvariantCulture),
            CoverageEndDate = entry.CoverageEndDate.ToString("yyyy-MM-dd", CultureInfo.InvariantCulture),
            DaysSinceCoverageEnded = entry.DaysSinceCoverageEnded,
            LastVerifiedAtUtc = entry.LastVerifiedAtUtc,
        };
    }

    private static ParkOpeningHoursExpiredDigestMissingHoursParkDocument ToDocument(ParkOpeningHoursExpiredDigestMissingHoursEntry entry)
    {
        return new ParkOpeningHoursExpiredDigestMissingHoursParkDocument
        {
            ParkId = entry.ParkId,
            ParkName = entry.ParkName,
            CountryCode = entry.CountryCode,
            Kind = entry.Kind.ToString(),
        };
    }
}
