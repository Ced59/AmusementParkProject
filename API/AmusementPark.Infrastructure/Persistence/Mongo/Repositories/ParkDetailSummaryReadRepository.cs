using AmusementPark.Application.Common.Requests;
using AmusementPark.Application.Features.Parks.Ports;
using AmusementPark.Application.Features.Parks.Results;
using AmusementPark.Application.Features.Ratings.Ports;
using AmusementPark.Application.Features.Ratings.Results;
using AmusementPark.Application.Features.Ratings.Services;
using AmusementPark.Core.Domain.Images;
using AmusementPark.Core.Domain.Parks;
using AmusementPark.Core.Domain.Ratings;
using AmusementPark.Infrastructure.Configuration.Mongo;
using AmusementPark.Infrastructure.Persistence.Mongo.Documents.Images;
using AmusementPark.Infrastructure.Persistence.Mongo.Documents.Parks;
using AmusementPark.Infrastructure.Persistence.Mongo.Documents.ParkPricing;
using AmusementPark.Infrastructure.Persistence.Mongo.Documents.Ratings;
using AmusementPark.Infrastructure.Persistence.Mongo.Mappers;
using MongoDB.Bson;
using MongoDB.Driver;
using ParkPricingEntity = AmusementPark.Core.Domain.Parks.ParkPricing;

namespace AmusementPark.Infrastructure.Persistence.Mongo.Repositories;

/// <summary>
/// Repository Mongo spécialisé pour le contrat public léger ParkDetailSummary.
/// </summary>
public sealed class ParkDetailSummaryReadRepository : IParkDetailSummaryReadRepository
{
    private readonly IMongoCollection<ParkDocument> parksCollection;
    private readonly IMongoCollection<ParkItemDocument> parkItemsCollection;
    private readonly IMongoCollection<ParkZoneDocument> parkZonesCollection;
    private readonly IMongoCollection<ImageDocument> imagesCollection;
    private readonly IMongoCollection<ParkFounderDocument> parkFoundersCollection;
    private readonly IMongoCollection<ParkOperatorDocument> parkOperatorsCollection;
    private readonly IMongoCollection<RatingAggregateDocument> ratingAggregatesCollection;
    private readonly RatingAggregateSourceReader ratingAggregateSourceReader;
    private readonly IMongoCollection<ParkPricingDocument> parkPricingCollection;
    private readonly TimeProvider timeProvider;

    public ParkDetailSummaryReadRepository(IMongoDatabase database, MongoDbSettings settings, TimeProvider? timeProvider = null)
    {
        this.parksCollection = database.GetCollection<ParkDocument>(settings.ParksCollectionName);
        this.parkItemsCollection = database.GetCollection<ParkItemDocument>(settings.ParkItemsCollectionName);
        this.parkZonesCollection = database.GetCollection<ParkZoneDocument>(settings.ParkZonesCollectionName);
        this.imagesCollection = database.GetCollection<ImageDocument>(settings.ImagesCollectionName);
        this.parkFoundersCollection = database.GetCollection<ParkFounderDocument>(settings.ParkFoundersCollectionName);
        this.parkOperatorsCollection = database.GetCollection<ParkOperatorDocument>(settings.ParkOperatorsCollectionName);
        this.ratingAggregatesCollection = database.GetCollection<RatingAggregateDocument>(settings.RatingAggregatesCollectionName);
        IMongoCollection<UserRatingDocument> userRatingsCollection = database.GetCollection<UserRatingDocument>(
            settings.UserRatingsCollectionName);
        this.ratingAggregateSourceReader = new RatingAggregateSourceReader(userRatingsCollection);
        this.parkPricingCollection = database.GetCollection<ParkPricingDocument>(settings.ParkPricingCollectionName);
        this.timeProvider = timeProvider ?? TimeProvider.System;
    }

    public async Task<ParkDetailSummaryResult?> GetAsync(string parkId, bool includeHidden, ClosedEntityFilter closedFilter, CancellationToken cancellationToken)
    {
        FilterDefinition<ParkDocument> parkFilter = Builders<ParkDocument>.Filter.Eq(document => document.Id, parkId);
        if (!includeHidden)
        {
            parkFilter &= Builders<ParkDocument>.Filter.Eq(document => document.IsVisible, true);
        }

        ParkDocument? parkDocument = await this.parksCollection.Find(parkFilter).FirstOrDefaultAsync(cancellationToken);
        if (parkDocument is null)
        {
            return null;
        }

        Task<IReadOnlyDictionary<ParkItemCategory, int>> countsTask = this.GetCountsByCategoryAsync(parkId, includeHidden, closedFilter, cancellationToken);
        Task<int> zoneCountTask = this.GetZoneCountAsync(parkId, includeHidden, cancellationToken);
        Task<int> mappableItemsCountTask = this.GetMappableItemsCountAsync(parkId, includeHidden, closedFilter, cancellationToken);
        Task<Image?> mainImageTask = this.GetMainImageAsync(parkDocument, cancellationToken);
        Task<string?> founderNameTask = this.GetFounderNameAsync(parkDocument.FounderId, cancellationToken);
        Task<string?> operatorNameTask = this.GetOperatorNameAsync(parkDocument.OperatorId, cancellationToken);
        Task<RatingSummaryResult> ratingTask = this.GetRatingSummaryAsync(
            parkDocument.Id,
            parkDocument.Status,
            cancellationToken);
        Task<ParkPricingEntity?> pricingTask = this.GetPricingAsync(parkDocument.Id, cancellationToken);

        await Task.WhenAll(countsTask, zoneCountTask, mappableItemsCountTask, mainImageTask, founderNameTask, operatorNameTask, ratingTask, pricingTask);

        IReadOnlyDictionary<ParkItemCategory, int> countsByCategory = await countsTask;
        int totalItems = countsByCategory.Values.Sum();
        Park park = parkDocument.ToDomain();
        ParkPricingEntity? pricing = await pricingTask;
        DateOnly currentDate = DateOnly.FromDateTime(this.timeProvider.GetUtcNow().UtcDateTime);

        return new ParkDetailSummaryResult
        {
            Park = park,
            MainImage = await mainImageTask,
            FounderName = await founderNameTask,
            OperatorName = await operatorNameTask,
            Rating = await ratingTask,
            HasCurrentPricing = park.Status.IsOpenToVisitors()
                && pricing is not null
                && pricing.HasPricedOffersValidOn(currentDate),
            Stats = new ParkDetailSummaryStatsResult
            {
                TotalItems = totalItems,
                ZoneCount = await zoneCountTask,
                MappableItemsCount = await mappableItemsCountTask,
                OfficialMapsCount = park.OfficialMaps.Count(officialMap => includeHidden || officialMap.IsPubliclyDisplayable()),
                AttractionCount = GetCount(countsByCategory, ParkItemCategory.Attraction),
                RestaurantCount = GetCount(countsByCategory, ParkItemCategory.Restaurant),
                ShowCount = GetCount(countsByCategory, ParkItemCategory.Show),
                ShopCount = GetCount(countsByCategory, ParkItemCategory.Shop),
                HotelCount = GetCount(countsByCategory, ParkItemCategory.Hotel),
                CountsByCategory = countsByCategory,
            },
        };
    }

    private async Task<ParkPricingEntity?> GetPricingAsync(string parkId, CancellationToken cancellationToken)
    {
        ParkPricingDocument? document = await this.parkPricingCollection
            .Find(item => item.ParkId == parkId)
            .FirstOrDefaultAsync(cancellationToken);
        return document?.ToDomain();
    }

    private async Task<int> GetMappableItemsCountAsync(string parkId, bool includeHidden, ClosedEntityFilter closedFilter, CancellationToken cancellationToken)
    {
        FilterDefinition<ParkItemDocument> validCoordinatesFilter = Builders<ParkItemDocument>.Filter.Ne(document => document.Latitude, null)
            & Builders<ParkItemDocument>.Filter.Ne(document => document.Longitude, null)
            & Builders<ParkItemDocument>.Filter.Gte(document => document.Latitude, -90d)
            & Builders<ParkItemDocument>.Filter.Lte(document => document.Latitude, 90d)
            & Builders<ParkItemDocument>.Filter.Gte(document => document.Longitude, -180d)
            & Builders<ParkItemDocument>.Filter.Lte(document => document.Longitude, 180d)
            & (Builders<ParkItemDocument>.Filter.Ne(document => document.Latitude, 0d)
                | Builders<ParkItemDocument>.Filter.Ne(document => document.Longitude, 0d));
        FilterDefinition<ParkItemDocument> filter = Builders<ParkItemDocument>.Filter.Eq(document => document.ParkId, parkId)
            & Builders<ParkItemDocument>.Filter.Ne(document => document.AdminReviewStatus, AdminReviewStatus.NotRelevant)
            & ParkItemClosedEntityMongoFilter.Build(closedFilter)
            & validCoordinatesFilter;
        if (!includeHidden)
        {
            filter &= Builders<ParkItemDocument>.Filter.Eq(document => document.IsVisible, true);
        }

        long count = await this.parkItemsCollection.CountDocumentsAsync(filter, cancellationToken: cancellationToken);
        return count > int.MaxValue ? int.MaxValue : checked((int)count);
    }

    private async Task<RatingSummaryResult> GetRatingSummaryAsync(
        string parkId,
        ParkStatus parkStatus,
        CancellationToken cancellationToken)
    {
        Task<RatingAggregateDocument> aggregateTask = this.ratingAggregatesCollection.Find(
                Builders<RatingAggregateDocument>.Filter.Eq(document => document.TargetType, RatingTargetType.Park)
                & Builders<RatingAggregateDocument>.Filter.Eq(document => document.TargetId, parkId))
            .FirstOrDefaultAsync(cancellationToken);
        Task<IReadOnlyCollection<RatingAggregateSourceFact>> sourceFactsTask =
            this.ratingAggregateSourceReader.ReadAsync(
                new[] { new RatingAggregateSourceTarget(RatingTargetType.Park, parkId) },
                cancellationToken);
        await Task.WhenAll(aggregateTask, sourceFactsTask);

        RatingAggregateDocument? aggregateDocument = await aggregateTask;
        RatingAggregate? aggregate = aggregateDocument?.ToDomain();
        if (aggregate is not null)
        {
            aggregate.SourceIntegrityIsValid = RatingAggregateSourceReader.TryVerifyAndHydrateProjection(
                aggregate,
                (await sourceFactsTask).SingleOrDefault());
        }

        return BuildRatingSummary(parkId, parkStatus, aggregate);
    }

    internal static RatingSummaryResult BuildRatingSummary(
        string parkId,
        ParkStatus parkStatus,
        RatingAggregate? aggregate)
    {
        return RatingResultFactory.CreateSummary(
            RatingTargetType.Park,
            parkId,
            aggregate,
            parkStatus.CanReceiveVisitorRatings(),
            aggregateIntegrityIsValid: aggregate is null ? true : null);
    }

    private async Task<IReadOnlyDictionary<ParkItemCategory, int>> GetCountsByCategoryAsync(string parkId, bool includeHidden, ClosedEntityFilter closedFilter, CancellationToken cancellationToken)
    {
        FilterDefinition<ParkItemDocument> filter = Builders<ParkItemDocument>.Filter.Eq(document => document.ParkId, parkId)
            & Builders<ParkItemDocument>.Filter.Ne(document => document.AdminReviewStatus, AdminReviewStatus.NotRelevant)
            & ParkItemClosedEntityMongoFilter.Build(closedFilter);
        if (!includeHidden)
        {
            filter &= Builders<ParkItemDocument>.Filter.Eq(document => document.IsVisible, true);
        }

        List<BsonDocument> aggregationResults = await this.parkItemsCollection.Aggregate()
            .Match(filter)
            .Group(new BsonDocument
            {
                { "_id", "$category" },
                { "count", new BsonDocument("$sum", 1) },
            })
            .ToListAsync(cancellationToken);

        Dictionary<ParkItemCategory, int> counts = new Dictionary<ParkItemCategory, int>();
        foreach (BsonDocument aggregationResult in aggregationResults)
        {
            BsonValue categoryValue = aggregationResult.GetValue("_id", BsonValue.Create(string.Empty));
            string categoryText = categoryValue.IsString ? categoryValue.AsString : categoryValue.ToString() ?? string.Empty;
            if (!Enum.TryParse(categoryText, true, out ParkItemCategory category))
            {
                continue;
            }

            BsonValue countValue = aggregationResult.GetValue("count", BsonValue.Create(0));
            counts[category] = countValue.IsNumeric ? countValue.ToInt32() : 0;
        }

        return counts;
    }

    private async Task<int> GetZoneCountAsync(string parkId, bool includeHidden, CancellationToken cancellationToken)
    {
        FilterDefinition<ParkZoneDocument> filter = Builders<ParkZoneDocument>.Filter.Eq(document => document.ParkId, parkId);
        if (!includeHidden)
        {
            filter &= Builders<ParkZoneDocument>.Filter.Eq(document => document.IsVisible, true);
        }

        long count = await this.parkZonesCollection.CountDocumentsAsync(filter, cancellationToken: cancellationToken);
        return count > int.MaxValue ? int.MaxValue : checked((int)count);
    }

    private async Task<Image?> GetMainImageAsync(ParkDocument parkDocument, CancellationToken cancellationToken)
    {
        // Same representative-photo rule as the park cards: the current published
        // park photo when one is designated, otherwise the most recent published
        // park photo. The logo below is only the fallback when no photo exists.
        FilterDefinition<ImageDocument> parkImageFilter = Builders<ImageDocument>.Filter.Eq(document => document.OwnerType, ImageOwnerType.Park)
            & Builders<ImageDocument>.Filter.Eq(document => document.OwnerId, parkDocument.Id);

        List<ImageDocument> parkImages = await this.imagesCollection.Find(parkImageFilter).ToListAsync(cancellationToken);
        ImageDocument? parkPhoto = SelectRepresentativeParkPhoto(parkImages);
        if (parkPhoto is not null)
        {
            return parkPhoto.ToDomain();
        }

        if (string.IsNullOrWhiteSpace(parkDocument.CurrentLogoImageId))
        {
            return null;
        }

        FilterDefinition<ImageDocument> logoFilter = Builders<ImageDocument>.Filter.Eq(document => document.Id, parkDocument.CurrentLogoImageId.Trim())
            & Builders<ImageDocument>.Filter.Eq(document => document.IsPublished, true);

        ImageDocument? logoImage = await this.imagesCollection.Find(logoFilter).FirstOrDefaultAsync(cancellationToken);
        return logoImage?.ToDomain();
    }

    internal static ImageDocument? SelectRepresentativeParkPhoto(IEnumerable<ImageDocument> parkImages)
    {
        return parkImages
            .Where(document => document.Category == ImageCategory.Park && document.IsPublished)
            .OrderByDescending(document => document.IsCurrent)
            .ThenByDescending(document => document.CreatedAt)
            .FirstOrDefault();
    }

    private async Task<string?> GetFounderNameAsync(string? founderId, CancellationToken cancellationToken)
    {
        string? normalizedFounderId = NormalizeOptionalString(founderId);
        if (normalizedFounderId is null)
        {
            return null;
        }

        string? name = await this.parkFoundersCollection.Find(founder => founder.Id == normalizedFounderId)
            .Project(founder => founder.Name)
            .FirstOrDefaultAsync(cancellationToken);

        return NormalizeOptionalString(name);
    }

    private async Task<string?> GetOperatorNameAsync(string? operatorId, CancellationToken cancellationToken)
    {
        string? normalizedOperatorId = NormalizeOptionalString(operatorId);
        if (normalizedOperatorId is null)
        {
            return null;
        }

        string? name = await this.parkOperatorsCollection.Find(parkOperator => parkOperator.Id == normalizedOperatorId)
            .Project(parkOperator => parkOperator.Name)
            .FirstOrDefaultAsync(cancellationToken);

        return NormalizeOptionalString(name);
    }

    private static int GetCount(IReadOnlyDictionary<ParkItemCategory, int> counts, ParkItemCategory category)
    {
        return counts.TryGetValue(category, out int count) ? count : 0;
    }

    private static string? NormalizeOptionalString(string? value)
    {
        return string.IsNullOrWhiteSpace(value) ? null : value.Trim();
    }

}
