using System.Text.Json;
using AmusementPark.Application.Common.Results;
using AmusementPark.Application.Errors;
using AmusementPark.Application.Features.AttractionManufacturers.Ports;
using AmusementPark.Application.Features.Images.Ports;
using AmusementPark.Application.Features.ParkFounders.Ports;
using AmusementPark.Application.Features.ParkGraphUpserts.Contracts;
using AmusementPark.Application.Features.ParkGraphUpserts.Handlers;
using AmusementPark.Application.Features.ParkGraphUpserts.Queries;
using AmusementPark.Application.Features.ParkGraphUpserts.Results;
using AmusementPark.Application.Features.ParkGraphUpserts.Services;
using AmusementPark.Application.Features.ParkItems.Ports;
using AmusementPark.Application.Features.ParkOperators.Ports;
using AmusementPark.Application.Features.Parks.Ports;
using AmusementPark.Application.Features.ParkZones.Ports;
using AmusementPark.Application.Features.Videos.Contracts;
using AmusementPark.Application.Features.Videos.Ports;
using AmusementPark.Core.Domain.Parks;
using AmusementPark.Core.Domain.Videos;
using AmusementPark.Core.Localization;
using Moq;
using Xunit;

namespace AmusementPark.Application.Tests.Features.ParkGraphUpserts.Handlers;

public sealed class ParkGraphExportVideosTests
{
    [Fact]
    public async Task HandleAsync_WhenVideosSectionIsSelected_ShouldExportParkAndItemVideos()
    {
        Park park = ParkGraphExportVideosTests.CreatePark();
        ParkItem item = new ParkItem
        {
            Id = "item-1",
            ParkId = "park-1",
            Name = "Big Coaster",
            Category = ParkItemCategory.Attraction,
            Type = ParkItemType.RollerCoaster,
            IsVisible = true,
        };
        Video parkVideo = ParkGraphExportVideosTests.CreateVideo("video-1", VideoOwnerType.Park, "park-1", "Présentation du parc");
        Video itemVideo = ParkGraphExportVideosTests.CreateVideo("video-2", VideoOwnerType.ParkItem, "item-1", "Big Coaster onride");

        Mock<IParkRepository> parkRepository = new Mock<IParkRepository>(MockBehavior.Strict);
        parkRepository
            .Setup(repository => repository.GetByIdAsync("park-1", true, It.IsAny<CancellationToken>()))
            .ReturnsAsync(park);
        Mock<IParkItemRepository> parkItemRepository = new Mock<IParkItemRepository>(MockBehavior.Strict);
        parkItemRepository
            .Setup(repository => repository.GetByParkIdAsync("park-1", true, It.IsAny<CancellationToken>()))
            .ReturnsAsync(new[] { item });
        Mock<IVideoRepository> videoRepository = new Mock<IVideoRepository>(MockBehavior.Strict);
        videoRepository
            .Setup(repository => repository.GetPageAsync(1, 100, It.IsAny<VideoSearchCriteria>(), It.IsAny<CancellationToken>()))
            .ReturnsAsync(new PagedResult<Video>(new[] { parkVideo, itemVideo }, 1, 100, 2));

        ExportParkGraphJsonQueryHandler handler = new ExportParkGraphJsonQueryHandler(
            parkRepository.Object,
            Mock.Of<IParkZoneRepository>(MockBehavior.Strict),
            parkItemRepository.Object,
            Mock.Of<IParkFounderRepository>(MockBehavior.Strict),
            Mock.Of<IParkOperatorRepository>(MockBehavior.Strict),
            Mock.Of<IAttractionManufacturerRepository>(MockBehavior.Strict),
            Mock.Of<IImageRepository>(MockBehavior.Strict),
            videoRepository: videoRepository.Object);

        ApplicationResult<ParkGraphJsonExportResult> result = await handler.HandleAsync(
            new ExportParkGraphJsonQuery("park-1", new[] { ParkGraphExportSection.Videos }),
            CancellationToken.None);

        Assert.True(result.IsSuccess);
        Assert.NotNull(result.Value);
        using JsonDocument document = JsonDocument.Parse(result.Value.Json);
        JsonElement videos = document.RootElement.GetProperty("videos");
        Assert.Equal(2, videos.GetArrayLength());
        JsonElement exportedParkVideo = videos.EnumerateArray().Single(video => video.GetProperty("videoId").GetString() == "video-1");
        Assert.Equal("Park", exportedParkVideo.GetProperty("ownerType").GetString());
        Assert.Equal("park", exportedParkVideo.GetProperty("ownerKey").GetString());
        Assert.Equal(125, exportedParkVideo.GetProperty("durationSeconds").GetInt64());
        Assert.Equal("Description française.", exportedParkVideo.GetProperty("descriptions").EnumerateArray().Single(text => text.GetProperty("languageCode").GetString() == "fr").GetProperty("value").GetString());
        JsonElement exportedItemVideo = videos.EnumerateArray().Single(video => video.GetProperty("videoId").GetString() == "video-2");
        Assert.Equal("ParkItem", exportedItemVideo.GetProperty("ownerType").GetString());
        Assert.Equal("item-1", exportedItemVideo.GetProperty("ownerKey").GetString());
        parkRepository.VerifyAll();
        parkItemRepository.VerifyAll();
        videoRepository.VerifyAll();
    }

    [Fact]
    public async Task HandleAsync_WhenVideosSectionIsNotSelected_ShouldNotExportVideos()
    {
        Park park = ParkGraphExportVideosTests.CreatePark();
        Mock<IParkRepository> parkRepository = new Mock<IParkRepository>(MockBehavior.Strict);
        parkRepository
            .Setup(repository => repository.GetByIdAsync("park-1", true, It.IsAny<CancellationToken>()))
            .ReturnsAsync(park);
        Mock<IVideoRepository> videoRepository = new Mock<IVideoRepository>(MockBehavior.Strict);

        ExportParkGraphJsonQueryHandler handler = new ExportParkGraphJsonQueryHandler(
            parkRepository.Object,
            Mock.Of<IParkZoneRepository>(MockBehavior.Strict),
            Mock.Of<IParkItemRepository>(MockBehavior.Strict),
            Mock.Of<IParkFounderRepository>(MockBehavior.Strict),
            Mock.Of<IParkOperatorRepository>(MockBehavior.Strict),
            Mock.Of<IAttractionManufacturerRepository>(MockBehavior.Strict),
            Mock.Of<IImageRepository>(MockBehavior.Strict),
            videoRepository: videoRepository.Object);

        ApplicationResult<ParkGraphJsonExportResult> result = await handler.HandleAsync(
            new ExportParkGraphJsonQuery("park-1", new[] { ParkGraphExportSection.ParkBasics }),
            CancellationToken.None);

        Assert.True(result.IsSuccess);
        Assert.NotNull(result.Value);
        using JsonDocument document = JsonDocument.Parse(result.Value.Json);
        Assert.False(document.RootElement.TryGetProperty("videos", out _));
        videoRepository.Verify(repository => repository.GetPageAsync(It.IsAny<int>(), It.IsAny<int>(), It.IsAny<VideoSearchCriteria>(), It.IsAny<CancellationToken>()), Times.Never);
        parkRepository.VerifyAll();
    }

    [Fact]
    public void BuildDocument_WhenVideosSectionIsSelected_ShouldIncludeVideos()
    {
        Park park = ParkGraphExportVideosTests.CreatePark();
        Video video = ParkGraphExportVideosTests.CreateVideo("video-1", VideoOwnerType.Park, "park-1", "Présentation du parc");
        ParkGraphJsonParkExportData data = new ParkGraphJsonParkExportData
        {
            Park = park,
            Videos = new[] { video },
        };
        HashSet<ParkGraphExportSection> sections = new HashSet<ParkGraphExportSection> { ParkGraphExportSection.Videos };

        Dictionary<string, object?> document = ParkGraphJsonExportDocumentFactory.BuildDocument(data, sections, new DateTime(2026, 12, 19, 12, 0, 0, DateTimeKind.Utc), "admin-bulk-park-graph-export");

        Assert.True(document.TryGetValue("videos", out object? videosValue));
        List<ParkGraphExportVideo> videos = Assert.IsType<List<ParkGraphExportVideo>>(videosValue);
        ParkGraphExportVideo exported = Assert.Single(videos);
        Assert.Equal("video-1", exported.VideoId);
        Assert.Equal("park", exported.OwnerKey);
        Assert.Equal(125, exported.DurationSeconds);
        Assert.Equal("YouTube", exported.HostingProvider);
    }

    [Fact]
    public void BuildDocument_WhenVideosSectionIsNotSelected_ShouldNotIncludeVideos()
    {
        Park park = ParkGraphExportVideosTests.CreatePark();
        Video video = ParkGraphExportVideosTests.CreateVideo("video-1", VideoOwnerType.Park, "park-1", "Présentation du parc");
        ParkGraphJsonParkExportData data = new ParkGraphJsonParkExportData
        {
            Park = park,
            Videos = new[] { video },
        };
        HashSet<ParkGraphExportSection> sections = new HashSet<ParkGraphExportSection> { ParkGraphExportSection.ParkBasics };

        Dictionary<string, object?> document = ParkGraphJsonExportDocumentFactory.BuildDocument(data, sections, new DateTime(2026, 12, 19, 12, 0, 0, DateTimeKind.Utc), "admin-bulk-park-graph-export");

        Assert.False(document.ContainsKey("videos"));
    }

    private static Park CreatePark()
    {
        return new Park
        {
            Id = "park-1",
            Name = "Video Park",
            CountryCode = "FR",
            Status = ParkStatus.Operating,
            IsVisible = true,
            AdminReviewStatus = AdminReviewStatus.Validated,
        };
    }

    private static Video CreateVideo(string id, VideoOwnerType ownerType, string ownerId, string title)
    {
        return new Video
        {
            Id = id,
            OwnerType = ownerType,
            OwnerId = ownerId,
            Type = VideoType.OnRide,
            HostingProvider = VideoHostingProvider.YouTube,
            OriginalUrl = "https://www.youtube.com/watch?v=abc123",
            CanonicalUrl = "https://www.youtube.com/watch?v=abc123",
            ExternalId = "abc123",
            Title = title,
            Duration = TimeSpan.FromSeconds(125),
            PublishedAtUtc = new DateTime(2026, 6, 1, 10, 0, 0, DateTimeKind.Utc),
            Titles = new List<LocalizedText>
            {
                new LocalizedText("fr", title),
            },
            Descriptions = new List<LocalizedText>
            {
                new LocalizedText("fr", "Description française."),
            },
            LanguageCodes = new List<string> { "fr" },
            IsPublished = true,
        };
    }
}
