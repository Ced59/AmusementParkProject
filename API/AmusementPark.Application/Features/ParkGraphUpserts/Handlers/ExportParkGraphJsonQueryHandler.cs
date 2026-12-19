using System.Globalization;
using System.Text;
using AmusementPark.Application.Features.AttractionManufacturers.Ports;
using AmusementPark.Application.Features.ParkFounders.Ports;
using AmusementPark.Application.Features.ParkGraphUpserts.Contracts;
using AmusementPark.Application.Features.ParkGraphUpserts.Results;
using AmusementPark.Application.Features.ParkOperators.Ports;
using AmusementPark.Application.Features.ParkOpeningHours.Ports;
using AmusementPark.Core.Domain.Images;
using AmusementPark.Core.Domain.Parks;
using AmusementPark.Core.Localization;
using System.Text.Json;
using System.Text.Json.Serialization;
using AmusementPark.Application.Abstractions;
using AmusementPark.Application.Errors;
using AmusementPark.Application.Features.History.Ports;
using AmusementPark.Application.Features.Images.Ports;
using AmusementPark.Application.Features.ParkGraphUpserts.Queries;
using AmusementPark.Application.Features.ParkGraphUpserts.Services;
using AmusementPark.Application.Features.ParkItems.Ports;
using AmusementPark.Application.Features.ParkPricing.Ports;
using ParkPricingEntity = AmusementPark.Core.Domain.Parks.ParkPricing;
using AmusementPark.Application.Features.Parks.Ports;
using AmusementPark.Application.Features.ParkZones.Ports;
using AmusementPark.Application.Features.StandaloneAttractions.Ports;
using AmusementPark.Core.Domain.History;
using AmusementPark.Application.Common.Results;
using AmusementPark.Application.Features.Videos.Ports;
using AmusementPark.Core.Domain.Videos;

namespace AmusementPark.Application.Features.ParkGraphUpserts.Handlers;
public sealed class ExportParkGraphJsonQueryHandler : IQueryHandler<ExportParkGraphJsonQuery, ApplicationResult<ParkGraphJsonExportResult>>, IQueryHandler<ExportStandaloneAttractionGraphJsonQuery, ApplicationResult<ParkGraphJsonExportResult>>
{
    internal static readonly JsonSerializerOptions ExportJsonOptions = ExportParkGraphJsonQueryHandler.BuildExportJsonOptions();
    internal static readonly IReadOnlySet<ParkGraphExportSection> AllExportSections = Enum.GetValues<ParkGraphExportSection>().ToHashSet();
    internal const string OpeningHoursDateFormat = "yyyy-MM-dd";
    internal const string OpeningHoursTimeFormat = "HH:mm";
    internal readonly IParkRepository parkRepository;
    internal readonly IParkZoneRepository parkZoneRepository;
    internal readonly IParkItemRepository parkItemRepository;
    internal readonly IParkFounderRepository parkFounderRepository;
    internal readonly IParkOperatorRepository parkOperatorRepository;
    internal readonly IAttractionManufacturerRepository attractionManufacturerRepository;
    internal readonly IImageRepository imageRepository;
    internal readonly IStandaloneAttractionRepository? standaloneAttractionRepository;
    internal readonly IParkOpeningHoursRepository? openingHoursRepository;
    internal readonly IHistoryEventRepository? historyEventRepository;
    internal readonly IParkPricingRepository? pricingRepository;
    internal readonly IStandaloneAttractionOpeningHoursRepository? standaloneOpeningHoursRepository;
    internal readonly IStandaloneAttractionPricingRepository? standalonePricingRepository;
    internal readonly IVideoRepository? videoRepository;
    public ExportParkGraphJsonQueryHandler(IParkRepository parkRepository, IParkZoneRepository parkZoneRepository, IParkItemRepository parkItemRepository, IParkFounderRepository parkFounderRepository, IParkOperatorRepository parkOperatorRepository, IAttractionManufacturerRepository attractionManufacturerRepository, IImageRepository imageRepository, IParkOpeningHoursRepository? openingHoursRepository = null, IHistoryEventRepository? historyEventRepository = null, IStandaloneAttractionRepository? standaloneAttractionRepository = null, IParkPricingRepository? pricingRepository = null, IStandaloneAttractionOpeningHoursRepository? standaloneOpeningHoursRepository = null, IStandaloneAttractionPricingRepository? standalonePricingRepository = null, IVideoRepository? videoRepository = null)
    {
        this.parkRepository = parkRepository;
        this.parkZoneRepository = parkZoneRepository;
        this.parkItemRepository = parkItemRepository;
        this.parkFounderRepository = parkFounderRepository;
        this.parkOperatorRepository = parkOperatorRepository;
        this.attractionManufacturerRepository = attractionManufacturerRepository;
        this.imageRepository = imageRepository;
        this.openingHoursRepository = openingHoursRepository;
        this.historyEventRepository = historyEventRepository;
        this.standaloneAttractionRepository = standaloneAttractionRepository;
        this.pricingRepository = pricingRepository;
        this.standaloneOpeningHoursRepository = standaloneOpeningHoursRepository;
        this.standalonePricingRepository = standalonePricingRepository;
        this.videoRepository = videoRepository;
    }

    public async Task<ApplicationResult<ParkGraphJsonExportResult>> HandleAsync(ExportParkGraphJsonQuery query, CancellationToken cancellationToken = default)
    {
        if (string.IsNullOrWhiteSpace(query.ParkId))
        {
            return ApplicationResult<ParkGraphJsonExportResult>.Failure(ApplicationErrors.Required("parkId"));
        }

        Park? park = await this.parkRepository.GetByIdAsync(query.ParkId.Trim(), true, cancellationToken);
        if (park is null)
        {
            return ApplicationResult<ParkGraphJsonExportResult>.Failure(ApplicationErrors.EntityNotFound(nameof(Park), query.ParkId));
        }

        return await this.ExportResolvedParkAsync(park, query.Sections, cancellationToken);
    }

    internal async Task<ApplicationResult<ParkGraphJsonExportResult>> ExportResolvedParkAsync(Park park, IReadOnlyCollection<ParkGraphExportSection>? requestedSections, CancellationToken cancellationToken = default)
    {
        ArgumentNullException.ThrowIfNull(park);
        IReadOnlySet<ParkGraphExportSection> sections = ExportParkGraphJsonQueryHandler.ResolveSections(requestedSections);
        bool includeZones = sections.Contains(ParkGraphExportSection.Zones);
        bool includeItems = sections.Contains(ParkGraphExportSection.Items);
        bool includeReferences = sections.Contains(ParkGraphExportSection.References);
        bool includeImages = sections.Contains(ParkGraphExportSection.Images);
        bool includeVideos = sections.Contains(ParkGraphExportSection.Videos);
        bool includeOpeningHours = sections.Contains(ParkGraphExportSection.OpeningHours);
        bool includePricing = sections.Contains(ParkGraphExportSection.Pricing);
        bool includeHistory = sections.Contains(ParkGraphExportSection.History);
        bool needsItems = includeItems || includeReferences || includeHistory || includeVideos;
        Task<IReadOnlyCollection<ParkZone>> zonesTask = includeZones ? this.parkZoneRepository.GetByParkIdAsync(park.Id, cancellationToken) : Task.FromResult<IReadOnlyCollection<ParkZone>>(Array.Empty<ParkZone>());
        Task<IReadOnlyCollection<ParkItem>> itemsTask = needsItems ? this.parkItemRepository.GetByParkIdAsync(park.Id, true, cancellationToken) : Task.FromResult<IReadOnlyCollection<ParkItem>>(Array.Empty<ParkItem>());
        await Task.WhenAll(zonesTask, itemsTask);
        IReadOnlyCollection<ParkZone> zones = await zonesTask;
        IReadOnlyCollection<ParkItem> items = await itemsTask;
        List<string> itemIds = items.Select(static item => item.Id).Where(static itemId => !string.IsNullOrWhiteSpace(itemId)).Distinct(StringComparer.Ordinal).ToList();
        List<string> founderIds = ExportParkGraphJsonQueryHandlerMappingExtensions.BuildDistinctIds(new[] { park.FounderId });
        List<string> operatorIds = ExportParkGraphJsonQueryHandlerMappingExtensions.BuildDistinctIds(new[] { park.OperatorId });
        List<string> manufacturerIds = items.Select(static item => item.AttractionDetails?.ManufacturerId).Where(static manufacturerId => !string.IsNullOrWhiteSpace(manufacturerId)).Select(static manufacturerId => manufacturerId ?? string.Empty).Distinct(StringComparer.Ordinal).OrderBy(static manufacturerId => manufacturerId, StringComparer.Ordinal).ToList();
        Task<IReadOnlyCollection<Image>> parkImagesTask = includeImages ? this.imageRepository.GetByOwnersAsync(ImageOwnerType.Park, new[] { park.Id }, null, cancellationToken) : Task.FromResult<IReadOnlyCollection<Image>>(Array.Empty<Image>());
        Task<IReadOnlyCollection<Image>> itemImagesTask = includeImages && includeItems && itemIds.Count > 0 ? this.imageRepository.GetByOwnersAsync(ImageOwnerType.ParkItem, itemIds, null, cancellationToken) : Task.FromResult<IReadOnlyCollection<Image>>(Array.Empty<Image>());
        Task<IReadOnlyCollection<Image>> founderImagesTask = includeImages && includeReferences && founderIds.Count > 0 ? this.imageRepository.GetByOwnersAsync(ImageOwnerType.ParkFounder, founderIds, null, cancellationToken) : Task.FromResult<IReadOnlyCollection<Image>>(Array.Empty<Image>());
        Task<IReadOnlyCollection<Image>> operatorImagesTask = includeImages && includeReferences && operatorIds.Count > 0 ? this.imageRepository.GetByOwnersAsync(ImageOwnerType.ParkOperator, operatorIds, null, cancellationToken) : Task.FromResult<IReadOnlyCollection<Image>>(Array.Empty<Image>());
        Task<IReadOnlyCollection<Image>> manufacturerImagesTask = includeImages && includeReferences && manufacturerIds.Count > 0 ? this.imageRepository.GetByOwnersAsync(ImageOwnerType.AttractionManufacturer, manufacturerIds, null, cancellationToken) : Task.FromResult<IReadOnlyCollection<Image>>(Array.Empty<Image>());
        Task<ParkOpeningHoursSchedule?> openingHoursTask = !includeOpeningHours || this.openingHoursRepository is null ? Task.FromResult<ParkOpeningHoursSchedule?>(null) : this.openingHoursRepository.GetByParkIdAsync(park.Id, cancellationToken);
        Task<ParkPricingEntity?> pricingTask = !includePricing || this.pricingRepository is null || !park.Status.IsOpenToVisitors() ? Task.FromResult<ParkPricingEntity?>(null) : this.pricingRepository.GetByParkIdAsync(park.Id, cancellationToken);
        Task<IReadOnlyCollection<HistoryEvent>> historyEventsTask = !includeHistory || this.historyEventRepository is null
            ? Task.FromResult<IReadOnlyCollection<HistoryEvent>>(Array.Empty<HistoryEvent>())
            : ParkGraphHistoryExportLoader.LoadAsync(this.historyEventRepository, park.Id, itemIds, cancellationToken);
        List<string> videoOwnerIds = new List<string> { park.Id };
        videoOwnerIds.AddRange(itemIds);
        Task<List<Video>> videosTask = includeVideos
            ? ParkGraphVideoExportLoader.LoadAsync(this.videoRepository, videoOwnerIds, cancellationToken)
            : Task.FromResult(new List<Video>());
        Task<ParkGraphExportReferences?> referencesTask = includeReferences ? this.MapOptionalReferencesAsync(park, manufacturerIds, cancellationToken) : Task.FromResult<ParkGraphExportReferences?>(null);
        await Task.WhenAll(parkImagesTask, itemImagesTask, founderImagesTask, operatorImagesTask, manufacturerImagesTask, openingHoursTask, pricingTask, historyEventsTask, videosTask, referencesTask);
        IReadOnlyCollection<Image> parkImages = await parkImagesTask;
        IReadOnlyCollection<Image> itemImages = await itemImagesTask;
        IReadOnlyCollection<Image> founderImages = await founderImagesTask;
        IReadOnlyCollection<Image> operatorImages = await operatorImagesTask;
        IReadOnlyCollection<Image> manufacturerImages = await manufacturerImagesTask;
        ParkOpeningHoursSchedule? openingHours = await openingHoursTask;
        ParkPricingEntity? pricing = await pricingTask;
        IReadOnlyCollection<HistoryEvent> historyEvents = await historyEventsTask;
        List<Video> videos = await videosTask;
        ParkGraphExportReferences? references = await referencesTask;
        DateTime exportedAtUtc = DateTime.UtcNow;
        Dictionary<string, object?> document = new Dictionary<string, object?>
        {
            ["documentType"] = "AmusementParkParkGraphUpsert",
            ["schemaVersion"] = "2026-09-05",
            ["mode"] = "merge",
            ["identity"] = ExportParkGraphJsonQueryHandler.MapIdentity(park),
        };
        Dictionary<string, object?> parkPatch = ExportParkGraphJsonQueryHandler.MapParkPatch(park, sections);
        if (parkPatch.Count > 0)
        {
            document["park"] = parkPatch;
        }

        if (includeReferences)
        {
            document["references"] = references ?? new ParkGraphExportReferences();
        }

        if (includeZones)
        {
            document["zones"] = zones.OrderBy(static zone => zone.SortOrder).ThenBy(static zone => zone.Name, StringComparer.OrdinalIgnoreCase).Select(static zone => ExportParkGraphJsonQueryHandler.MapZone(zone)).ToList();
        }

        if (includeItems)
        {
            document["items"] = items.OrderBy(static item => item.Name, StringComparer.OrdinalIgnoreCase).Select(static item => ExportParkGraphJsonQueryHandler.MapItem(item)).ToList();
        }

        if (includeImages)
        {
            document["images"] = parkImages.Concat(itemImages).Concat(operatorImages).Concat(founderImages).Concat(manufacturerImages).OrderBy(static image => image.OwnerType.ToString(), StringComparer.Ordinal).ThenBy(static image => image.OwnerId, StringComparer.Ordinal).ThenBy(static image => image.OriginalFileName, StringComparer.OrdinalIgnoreCase).Select(image => ExportParkGraphJsonQueryHandler.MapImage(image, park.Id)).ToList();
        }

        if (includeVideos)
        {
            document["videos"] = videos.OrderBy(static video => video.OwnerType.ToString(), StringComparer.Ordinal).ThenBy(static video => video.OwnerId, StringComparer.Ordinal).ThenBy(static video => video.Title, StringComparer.OrdinalIgnoreCase).Select(video => ExportParkGraphJsonQueryHandler.MapVideo(video, park.Id)).ToList();
        }

        if (includeOpeningHours)
        {
            document["openingHours"] = openingHours is null ? null : ExportParkGraphJsonQueryHandlerMappingExtensions.MapOpeningHours(openingHours);
        }

        if (includePricing)
        {
            document["pricing"] = park.Status.IsOpenToVisitors() && pricing is not null ? ParkGraphPricingExportMapper.Map(pricing) : null;
        }

        if (includeHistory)
        {
            document["history"] = ExportParkGraphJsonQueryHandlerHistoryMappingExtensions.MapHistory(historyEvents);
        }

        document["metadata"] = new ParkGraphExportMetadata
        {
            ExportedAtUtc = exportedAtUtc,
        };
        byte[] content = JsonSerializer.SerializeToUtf8Bytes(document, ExportParkGraphJsonQueryHandler.ExportJsonOptions);
        return ApplicationResult<ParkGraphJsonExportResult>.Success(new ParkGraphJsonExportResult { FileName = ExportParkGraphJsonQueryHandlerMappingExtensions.BuildFileName(park, exportedAtUtc), Content = content, });
    }

    internal static JsonSerializerOptions BuildExportJsonOptions()
    {
        JsonSerializerOptions options = new JsonSerializerOptions(JsonSerializerDefaults.Web)
        {
            WriteIndented = true,
        };
        options.Converters.Add(new JsonStringEnumConverter());
        return options;
    }

    internal static IReadOnlySet<ParkGraphExportSection> ResolveSections(IReadOnlyCollection<ParkGraphExportSection>? sections)
    {
        if (sections is null)
        {
            return ExportParkGraphJsonQueryHandler.AllExportSections;
        }

        return sections.Distinct().ToHashSet();
    }

    internal async Task<ParkGraphExportReferences?> MapOptionalReferencesAsync(Park park, IReadOnlyCollection<string> manufacturerIds, CancellationToken cancellationToken)
    {
        return await this.MapReferencesAsync(park, manufacturerIds, cancellationToken);
    }

    internal static Dictionary<string, object?> MapParkPatch(Park park, IReadOnlySet<ParkGraphExportSection> sections)
    {
        Dictionary<string, object?> patch = new Dictionary<string, object?>();
        if (sections.Contains(ParkGraphExportSection.ParkBasics))
        {
            patch["id"] = park.Id;
            patch["name"] = park.Name;
            patch["countryCode"] = park.CountryCode;
            patch["type"] = park.Type;
            patch["status"] = park.Status;
            patch["openingDate"] = park.OpeningDate;
            patch["closingDate"] = park.ClosingDate;
            patch["openingDateText"] = park.OpeningDateText;
            patch["closingDateText"] = park.ClosingDateText;
            patch["founderId"] = park.FounderId;
            patch["founderKey"] = park.FounderId;
            patch["operatorId"] = park.OperatorId;
            patch["operatorKey"] = park.OperatorId;
            patch["websiteUrl"] = park.WebsiteUrl;
        }

        if (sections.Contains(ParkGraphExportSection.ParkAudience))
        {
            patch["audienceClassification"] = park.AudienceClassification;
        }

        if (sections.Contains(ParkGraphExportSection.ParkLocation))
        {
            patch["countryCode"] = park.CountryCode;
            patch["street"] = park.Street;
            patch["city"] = park.City;
            patch["postalCode"] = park.PostalCode;
            patch["latitude"] = park.Position?.Latitude;
            patch["longitude"] = park.Position?.Longitude;
        }

        if (sections.Contains(ParkGraphExportSection.ParkAdministration))
        {
            patch["isVisible"] = park.IsVisible;
            patch["adminReviewStatus"] = park.AdminReviewStatus;
        }

        if (sections.Contains(ParkGraphExportSection.ParkDescriptions))
        {
            patch["descriptions"] = ExportParkGraphJsonQueryHandlerMappingExtensions.CopyLocalizedTexts(park.Descriptions);
        }

        if (sections.Contains(ParkGraphExportSection.ParkHomeFeature))
        {
            patch["isFeaturedOnHome"] = park.IsFeaturedOnHome;
            patch["featuredHomeOrder"] = park.FeaturedHomeOrder;
            patch["isFeaturedOnHomeSponsored"] = park.IsFeaturedOnHomeSponsored;
        }

        if (sections.Contains(ParkGraphExportSection.OfficialMaps))
        {
            patch["officialMaps"] = ParkGraphOfficialMapExportMapper.Map(park.OfficialMaps);
        }

        return patch;
    }

    internal async Task<ParkGraphExportReferences> MapReferencesAsync(Park park, IReadOnlyCollection<string> manufacturerIds, CancellationToken cancellationToken)
    {
        Task<ParkFounder?> founderTask = string.IsNullOrWhiteSpace(park.FounderId) ? Task.FromResult<ParkFounder?>(null) : this.parkFounderRepository.GetByIdAsync(park.FounderId, cancellationToken);
        Task<ParkOperator?> operatorTask = string.IsNullOrWhiteSpace(park.OperatorId) ? Task.FromResult<ParkOperator?>(null) : this.parkOperatorRepository.GetByIdAsync(park.OperatorId, cancellationToken);
        Task<IReadOnlyCollection<AttractionManufacturer>> manufacturersTask = manufacturerIds.Count == 0 ? Task.FromResult<IReadOnlyCollection<AttractionManufacturer>>(Array.Empty<AttractionManufacturer>()) : this.attractionManufacturerRepository.GetByIdsAsync(manufacturerIds, cancellationToken);
        await Task.WhenAll(founderTask, operatorTask, manufacturersTask);
        ParkFounder? founder = await founderTask;
        ParkOperator? parkOperator = await operatorTask;
        IReadOnlyCollection<AttractionManufacturer> manufacturerEntities = await manufacturersTask;
        List<ParkGraphExportFounder> founders = founder is null ? new List<ParkGraphExportFounder>() : new List<ParkGraphExportFounder>
        {
            ExportParkGraphJsonQueryHandlerMappingExtensions.MapFounder(founder)
        };
        List<ParkGraphExportOperator> operators = parkOperator is null ? new List<ParkGraphExportOperator>() : new List<ParkGraphExportOperator>
        {
            ExportParkGraphJsonQueryHandlerMappingExtensions.MapOperator(parkOperator)
        };
        List<ParkGraphExportManufacturer> manufacturers = manufacturerEntities.OrderBy(static manufacturer => manufacturer.Id, StringComparer.Ordinal).Select(static manufacturer => ExportParkGraphJsonQueryHandlerMappingExtensions.MapManufacturer(manufacturer)).ToList();
        return new ParkGraphExportReferences
        {
            Founders = founders,
            Operators = operators,
            Manufacturers = manufacturers,
        };
    }

    internal static ParkGraphExportIdentity MapIdentity(Park park)
    {
        return new ParkGraphExportIdentity
        {
            ParkId = park.Id,
            Id = park.Id,
            Name = park.Name,
            CountryCode = park.CountryCode,
        };
    }

    internal static ParkGraphExportZone MapZone(ParkZone zone)
    {
        return new ParkGraphExportZone
        {
            Key = zone.Id,
            Id = zone.Id,
            Name = zone.Name,
            Names = ExportParkGraphJsonQueryHandlerMappingExtensions.CopyLocalizedTexts(zone.Names),
            Slug = zone.Slug,
            Descriptions = ExportParkGraphJsonQueryHandlerMappingExtensions.CopyLocalizedTexts(zone.Descriptions),
            IsVisible = zone.IsVisible,
            SortOrder = zone.SortOrder,
            Latitude = zone.Position?.Latitude,
            Longitude = zone.Position?.Longitude,
        };
    }

    internal static ParkGraphExportItem MapItem(ParkItem item)
    {
        return new ParkGraphExportItem
        {
            Key = item.Id,
            Id = item.Id,
            Name = item.Name,
            Category = item.Category,
            Type = item.Type,
            Subtype = item.Subtype,
            ZoneId = item.ZoneId,
            ZoneKey = item.ZoneId,
            Descriptions = ExportParkGraphJsonQueryHandlerMappingExtensions.CopyLocalizedTexts(item.Descriptions),
            AttractionDetails = item.AttractionDetails is null ? null : ExportParkGraphJsonQueryHandler.MapAttractionDetails(item.AttractionDetails),
            AttractionLocations = item.AttractionLocations,
            IsVisible = item.IsVisible,
            AdminReviewStatus = item.AdminReviewStatus,
            Latitude = item.Position?.Latitude,
            Longitude = item.Position?.Longitude,
        };
    }

    internal static ParkGraphExportAttractionDetails MapAttractionDetails(AttractionDetails details, bool includeReferenceKey = true)
    {
        return new ParkGraphExportAttractionDetails
        {
            ManufacturerId = details.ManufacturerId,
            ManufacturerKey = includeReferenceKey ? details.ManufacturerId : null,
            Model = details.Model,
            ExternalSource = details.ExternalSource,
            ExternalId = details.ExternalId,
            SourceUrl = details.SourceUrl,
            Status = details.Status,
            MaterialType = details.MaterialType,
            SeatingType = details.SeatingType,
            LaunchType = details.LaunchType,
            RestraintType = details.RestraintType,
            IsLaunched = details.IsLaunched,
            OpeningDate = details.OpeningDate,
            ClosingDate = details.ClosingDate,
            OpeningDateText = details.OpeningDateText,
            ClosingDateText = details.ClosingDateText,
            DurationInSeconds = details.DurationInSeconds,
            CapacityPerHour = details.CapacityPerHour,
            HeightInFeet = details.HeightInFeet,
            HeightInMeters = details.HeightInMeters,
            LengthInFeet = details.LengthInFeet,
            LengthInMeters = details.LengthInMeters,
            SpeedInMph = details.SpeedInMph,
            SpeedInKmH = details.SpeedInKmH,
            DropInFeet = details.DropInFeet,
            DropInMeters = details.DropInMeters,
            InversionCount = details.InversionCount,
            TrainCount = details.TrainCount,
            CarsPerTrain = details.CarsPerTrain,
            RidersPerVehicle = details.RidersPerVehicle,
            HasSingleRider = details.HasSingleRider,
            HasFastPass = details.HasFastPass,
            IsAccessibleForReducedMobility = details.IsAccessibleForReducedMobility,
            IsIndoor = details.IsIndoor,
            WaterExposureLevel = details.WaterExposureLevel,
            AccessConditions = details.AccessConditions.ToList(),
        };
    }

    internal static ParkGraphExportImage MapImage(Image image, string parkId)
    {
        return new ParkGraphExportImage
        {
            ImageId = image.Id,
            Id = image.Id,
            OwnerType = image.OwnerType,
            OwnerId = image.OwnerId,
            OwnerKey = ExportParkGraphJsonQueryHandlerMappingExtensions.BuildImageOwnerKey(image, parkId),
            Category = image.Category,
            IsPublished = image.IsPublished,
            IsCurrent = image.IsCurrent,
            SetAsCurrent = image.IsCurrent,
            WithWatermark = false,
            IsWatermarked = image.IsWatermarked,
            SourceUrl = image.SourceUrl,
            InternalUrl = ExportParkGraphJsonQueryHandlerMappingExtensions.BuildInternalImageUrl(image.Id),
            Description = image.Description,
            AltTexts = ExportParkGraphJsonQueryHandlerMappingExtensions.CopyLocalizedTexts(image.AltTexts),
            Captions = ExportParkGraphJsonQueryHandlerMappingExtensions.CopyLocalizedTexts(image.Captions),
            Credits = ExportParkGraphJsonQueryHandlerMappingExtensions.CopyLocalizedTexts(image.Credits),
            TagIds = image.TagIds.ToList(),
            GeoLocation = image.GeoLocation,
            OriginalFileName = image.OriginalFileName,
            ContentType = image.ContentType,
            Width = image.Width,
            Height = image.Height,
            SizeInBytes = image.SizeInBytes,
        };
    }

    internal static ParkGraphExportVideo MapVideo(Video video, string parkId)
    {
        return new ParkGraphExportVideo
        {
            VideoId = video.Id,
            Id = video.Id,
            OwnerType = video.OwnerType.ToString(),
            OwnerId = video.OwnerId ?? string.Empty,
            OwnerKey = ExportParkGraphJsonQueryHandlerMappingExtensions.BuildVideoOwnerKey(video, parkId),
            Type = video.Type.ToString(),
            HostingProvider = video.HostingProvider.ToString(),
            OriginalUrl = video.OriginalUrl,
            CanonicalUrl = video.CanonicalUrl,
            EmbedUrl = video.EmbedUrl,
            ExternalId = video.ExternalId,
            Title = video.Title,
            Description = video.Description,
            Titles = ExportParkGraphJsonQueryHandlerMappingExtensions.CopyLocalizedTexts(video.Titles),
            Descriptions = ExportParkGraphJsonQueryHandlerMappingExtensions.CopyLocalizedTexts(video.Descriptions),
            CreatorName = video.CreatorName,
            CreatorUrl = video.CreatorUrl,
            ThumbnailUrl = video.ThumbnailUrl,
            ThumbnailImageId = video.ThumbnailImageId,
            DurationSeconds = video.Duration.HasValue ? (long)video.Duration.Value.TotalSeconds : null,
            PublishedAtUtc = video.PublishedAtUtc,
            LanguageCodes = video.LanguageCodes.ToList(),
            TagIds = video.TagIds.ToList(),
            IsPublished = video.IsPublished,
            ExternalMetadata = new ParkGraphExportVideoExternalMetadata
            {
                Source = video.ExternalMetadata.Source,
                FetchedAtUtc = video.ExternalMetadata.FetchedAtUtc,
                ProviderTitle = video.ExternalMetadata.ProviderTitle,
                ProviderDescription = video.ExternalMetadata.ProviderDescription,
                ProviderChannelId = video.ExternalMetadata.ProviderChannelId,
                ProviderChannelUrl = video.ExternalMetadata.ProviderChannelUrl,
                ProviderViewCount = video.ExternalMetadata.ProviderViewCount,
            },
        };
    }

    public Task<ApplicationResult<ParkGraphJsonExportResult>> HandleAsync(ExportStandaloneAttractionGraphJsonQuery query, CancellationToken cancellationToken = default)
    {
        return ExportParkGraphJsonQueryHandlerStandaloneAttractionExtensions.HandleAsync(this, query, cancellationToken);
    }
}
