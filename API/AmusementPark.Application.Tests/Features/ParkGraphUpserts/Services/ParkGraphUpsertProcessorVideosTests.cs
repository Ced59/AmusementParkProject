using System.Text.Json;
using AmusementPark.Application.Abstractions;
using AmusementPark.Application.Common.Contracts;
using AmusementPark.Application.Common.Measurements;
using AmusementPark.Application.Common.Results;
using AmusementPark.Application.Errors;
using AmusementPark.Application.Features.AttractionManufacturers.Ports;
using AmusementPark.Application.Features.Comments.Ports;
using AmusementPark.Application.Features.Images.Ports;
using AmusementPark.Application.Features.ParkFounders.Ports;
using AmusementPark.Application.Features.ParkGraphUpserts.Contracts;
using AmusementPark.Application.Features.ParkGraphUpserts.Ports;
using AmusementPark.Application.Features.ParkGraphUpserts.Results;
using AmusementPark.Application.Features.ParkGraphUpserts.Services;
using AmusementPark.Application.Features.ParkItems.Ports;
using AmusementPark.Application.Features.ParkOperators.Ports;
using AmusementPark.Application.Features.ParkPricing.Ports;
using AmusementPark.Application.Features.Parks.Ports;
using AmusementPark.Application.Features.ParkZones.Ports;
using AmusementPark.Application.Features.Search;
using AmusementPark.Application.Features.Search.Ports;
using AmusementPark.Application.Features.Seo.Models;
using AmusementPark.Application.Features.Seo.Ports;
using AmusementPark.Application.Features.Videos.Commands;
using AmusementPark.Application.Features.Videos.Contracts;
using AmusementPark.Application.Features.Videos.Ports;
using AmusementPark.Core.Domain.Comments;
using AmusementPark.Core.Domain.Images;
using AmusementPark.Core.Domain.Parks;
using AmusementPark.Core.Domain.Videos;
using AmusementPark.Core.Localization;
using Moq;
using Xunit;

namespace AmusementPark.Application.Tests.Features.ParkGraphUpserts.Services;

public sealed class ParkGraphUpsertProcessorVideosTests
{
    [Fact]
    public async Task PreviewAsync_WhenCreatingParkVideo_ShouldReportCreationWithoutDispatchingHandler()
    {
        Park park = ParkGraphUpsertProcessorVideosTests.CreatePark();
        ParkGraphVideosTestContext context = ParkGraphUpsertProcessorVideosTests.CreateContext(park, apply: false, items: Array.Empty<ParkItem>());

        ApplicationResult<ParkGraphUpsertResult> result = await context.Processor.PreviewAsync(
            ParkGraphUpsertProcessorVideosTests.CreateRequest("""
            {
              "identity": { "parkId": "park-1" },
              "videos": [
                {
                  "ownerKey": "park",
                  "type": "OnRide",
                  "originalUrl": "https://www.youtube.com/watch?v=abc123",
                  "title": "Onride du grand huit",
                  "descriptions": [
                    { "languageCode": "fr", "value": "Onride du grand huit du parc." }
                  ]
                }
              ]
            }
            """),
            "user-1",
            CancellationToken.None);

        Assert.True(result.IsSuccess);
        Assert.NotNull(result.Value);
        Assert.True(result.Value.CanApply);
        Assert.Empty(result.Value.Errors);
        ParkGraphUpsertChange change = Assert.Single(result.Value.Changes, static candidate => candidate.EntityType == "Video");
        Assert.Equal("Created", change.ChangeType);
        Assert.Contains(change.Fields, static field => field.Field == "descriptions.fr");
        context.CreateVideoHandler.Verify(handler => handler.HandleAsync(It.IsAny<CreateVideoCommand>(), It.IsAny<CancellationToken>()), Times.Never);
        context.VerifyAll();
    }

    [Fact]
    public async Task ApplyAsync_WhenCreatingItemVideoByOwnerKey_ShouldDispatchCreateVideoCommand()
    {
        Park park = ParkGraphUpsertProcessorVideosTests.CreatePark();
        ParkItem item = ParkGraphUpsertProcessorVideosTests.CreateItem();
        ParkGraphVideosTestContext context = ParkGraphUpsertProcessorVideosTests.CreateContext(park, apply: true, items: new[] { item });
        CreateVideoCommand? capturedCommand = null;
        context.CreateVideoHandler
            .Setup(handler => handler.HandleAsync(It.IsAny<CreateVideoCommand>(), It.IsAny<CancellationToken>()))
            .Callback<CreateVideoCommand, CancellationToken>((command, _) => capturedCommand = command)
            .ReturnsAsync((CreateVideoCommand command, CancellationToken _) => ApplicationResult<Video>.Success(new Video { Id = "video-new", OriginalUrl = command.Video.OriginalUrl, OwnerType = command.Video.OwnerType, OwnerId = command.Video.OwnerId }));

        ApplicationResult<ParkGraphUpsertResult> result = await context.Processor.ApplyAsync(
            ParkGraphUpsertProcessorVideosTests.CreateRequest("""
            {
              "identity": { "parkId": "park-1" },
              "items": [
                { "key": "ride", "id": "item-1", "name": "Big Coaster", "category": "Attraction", "type": "RollerCoaster" }
              ],
              "videos": [
                {
                  "ownerType": "ParkItem",
                  "ownerKey": "ride",
                  "type": "OnRide",
                  "originalUrl": "https://www.youtube.com/watch?v=ride1",
                  "title": "Big Coaster onride"
                }
              ]
            }
            """),
            "user-1",
            CancellationToken.None);

        Assert.True(result.IsSuccess);
        Assert.NotNull(result.Value);
        Assert.Empty(result.Value.Errors);
        ParkGraphUpsertChange change = Assert.Single(result.Value.Changes, static candidate => candidate.EntityType == "Video");
        Assert.Equal("Created", change.ChangeType);
        Assert.Equal("video-new", change.EntityId);
        Assert.NotNull(capturedCommand);
        Assert.Equal(VideoOwnerType.ParkItem, capturedCommand.Video.OwnerType);
        Assert.Equal("item-1", capturedCommand.Video.OwnerId);
        Assert.Equal(VideoType.OnRide, capturedCommand.Video.Type);
        context.VerifyAll();
    }

    [Fact]
    public async Task ApplyAsync_WhenCreatingVideoWithExistingItemIdAsOwnerKeyWithoutItemsPatch_ShouldResolveOwner()
    {
        Park park = ParkGraphUpsertProcessorVideosTests.CreatePark();
        ParkItem item = ParkGraphUpsertProcessorVideosTests.CreateItem();
        ParkGraphVideosTestContext context = ParkGraphUpsertProcessorVideosTests.CreateContext(park, apply: true, items: new[] { item });
        CreateVideoCommand? capturedCommand = null;
        context.CreateVideoHandler
            .Setup(handler => handler.HandleAsync(It.IsAny<CreateVideoCommand>(), It.IsAny<CancellationToken>()))
            .Callback<CreateVideoCommand, CancellationToken>((command, _) => capturedCommand = command)
            .ReturnsAsync((CreateVideoCommand command, CancellationToken _) => ApplicationResult<Video>.Success(new Video { Id = "video-new", OriginalUrl = command.Video.OriginalUrl, OwnerType = command.Video.OwnerType, OwnerId = command.Video.OwnerId }));

        ApplicationResult<ParkGraphUpsertResult> result = await context.Processor.ApplyAsync(
            ParkGraphUpsertProcessorVideosTests.CreateRequest("""
            {
              "identity": { "parkId": "park-1" },
              "videos": [
                {
                  "ownerKey": "item-1",
                  "type": "OnRide",
                  "originalUrl": "https://www.youtube.com/watch?v=exported",
                  "title": "Big Coaster onride"
                }
              ]
            }
            """),
            "user-1",
            CancellationToken.None);

        Assert.True(result.IsSuccess);
        Assert.NotNull(result.Value);
        Assert.Empty(result.Value.Errors);
        ParkGraphUpsertChange change = Assert.Single(result.Value.Changes, static candidate => candidate.EntityType == "Video");
        Assert.Equal("Created", change.ChangeType);
        Assert.NotNull(capturedCommand);
        Assert.Equal(VideoOwnerType.ParkItem, capturedCommand.Video.OwnerType);
        Assert.Equal("item-1", capturedCommand.Video.OwnerId);
        context.VerifyAll();
    }

    [Fact]
    public async Task ApplyAsync_WhenCreatingSingleLanguageVideo_ShouldDispatchWriteModelWithOnlyDeclaredLanguage()
    {
        Park park = ParkGraphUpsertProcessorVideosTests.CreatePark();
        ParkGraphVideosTestContext context = ParkGraphUpsertProcessorVideosTests.CreateContext(park, apply: true, items: Array.Empty<ParkItem>());
        CreateVideoCommand? capturedCommand = null;
        context.CreateVideoHandler
            .Setup(handler => handler.HandleAsync(It.IsAny<CreateVideoCommand>(), It.IsAny<CancellationToken>()))
            .Callback<CreateVideoCommand, CancellationToken>((command, _) => capturedCommand = command)
            .ReturnsAsync((CreateVideoCommand command, CancellationToken _) => ApplicationResult<Video>.Success(new Video { Id = "video-fr", OriginalUrl = command.Video.OriginalUrl, OwnerType = command.Video.OwnerType, OwnerId = command.Video.OwnerId }));

        ApplicationResult<ParkGraphUpsertResult> result = await context.Processor.ApplyAsync(
            ParkGraphUpsertProcessorVideosTests.CreateRequest("""
            {
              "identity": { "parkId": "park-1" },
              "videos": [
                {
                  "ownerKey": "park",
                  "type": "OffRide",
                  "originalUrl": "https://www.youtube.com/watch?v=fronly",
                  "languageCodes": [ "fr" ],
                  "titles": [
                    { "languageCode": "fr", "value": "Le grand huit vu du sol" }
                  ],
                  "descriptions": [
                    { "languageCode": "fr", "value": "Vue externe du grand huit, filmée depuis l'allée du parc." }
                  ]
                }
              ]
            }
            """),
            "user-1",
            CancellationToken.None);

        Assert.True(result.IsSuccess);
        Assert.NotNull(result.Value);
        Assert.True(result.Value.CanApply);
        Assert.Empty(result.Value.Errors);
        ParkGraphUpsertChange change = Assert.Single(result.Value.Changes, static candidate => candidate.EntityType == "Video");
        Assert.Equal("Created", change.ChangeType);
        Assert.NotNull(capturedCommand);
        Assert.Equal(new[] { "fr" }, capturedCommand.Video.LanguageCodes);
        LocalizedTextValue title = Assert.Single(capturedCommand.Video.Titles);
        Assert.Equal("fr", title.LanguageCode);
        LocalizedTextValue description = Assert.Single(capturedCommand.Video.Descriptions);
        Assert.Equal("fr", description.LanguageCode);
        context.VerifyAll();
    }

    [Fact]
    public async Task PreviewAsync_WhenUpdatingLocalizedDescriptions_ShouldReportFieldChangesWithoutDispatchingHandler()
    {
        Park park = ParkGraphUpsertProcessorVideosTests.CreatePark();
        Video existing = ParkGraphUpsertProcessorVideosTests.CreateExistingVideo();
        ParkGraphVideosTestContext context = ParkGraphUpsertProcessorVideosTests.CreateContext(park, apply: false, items: Array.Empty<ParkItem>());
        context.VideoRepository
            .Setup(repository => repository.GetByIdAsync("video-1", It.IsAny<CancellationToken>()))
            .ReturnsAsync(existing);

        ApplicationResult<ParkGraphUpsertResult> result = await context.Processor.PreviewAsync(
            ParkGraphUpsertProcessorVideosTests.CreateRequest("""
            {
              "identity": { "parkId": "park-1" },
              "videos": [
                {
                  "videoId": "video-1",
                  "descriptions": [
                    { "languageCode": "fr", "value": "Nouvelle description française." },
                    { "languageCode": "en", "value": "New English description." }
                  ]
                }
              ]
            }
            """),
            "user-1",
            CancellationToken.None);

        Assert.True(result.IsSuccess);
        Assert.NotNull(result.Value);
        Assert.True(result.Value.CanApply);
        ParkGraphUpsertChange change = Assert.Single(result.Value.Changes, static candidate => candidate.EntityType == "Video");
        Assert.Equal("Updated", change.ChangeType);
        Assert.Contains(change.Fields, static field => field.Field == "descriptions.fr" && field.NewValue == "Nouvelle description française.");
        Assert.Contains(change.Fields, static field => field.Field == "descriptions.en" && field.NewValue == "New English description.");
        context.UpdateVideoHandler.Verify(handler => handler.HandleAsync(It.IsAny<UpdateVideoCommand>(), It.IsAny<CancellationToken>()), Times.Never);
        context.VerifyAll();
    }

    [Fact]
    public async Task ApplyAsync_WhenUpdatingLocalizedDescriptions_ShouldDispatchMergedWriteModel()
    {
        Park park = ParkGraphUpsertProcessorVideosTests.CreatePark();
        Video existing = ParkGraphUpsertProcessorVideosTests.CreateExistingVideo();
        ParkGraphVideosTestContext context = ParkGraphUpsertProcessorVideosTests.CreateContext(park, apply: true, items: Array.Empty<ParkItem>());
        context.VideoRepository
            .Setup(repository => repository.GetByIdAsync("video-1", It.IsAny<CancellationToken>()))
            .ReturnsAsync(existing);
        UpdateVideoCommand? capturedCommand = null;
        context.UpdateVideoHandler
            .Setup(handler => handler.HandleAsync(It.IsAny<UpdateVideoCommand>(), It.IsAny<CancellationToken>()))
            .Callback<UpdateVideoCommand, CancellationToken>((command, _) => capturedCommand = command)
            .ReturnsAsync((UpdateVideoCommand command, CancellationToken _) => ApplicationResult<Video>.Success(existing));

        ApplicationResult<ParkGraphUpsertResult> result = await context.Processor.ApplyAsync(
            ParkGraphUpsertProcessorVideosTests.CreateRequest("""
            {
              "identity": { "parkId": "park-1" },
              "videos": [
                {
                  "videoId": "video-1",
                  "descriptions": [
                    { "languageCode": "fr", "value": "Nouvelle description française." }
                  ],
                  "durationSeconds": 95,
                  "publishedAtUtc": "2026-06-01T10:00:00Z"
                }
              ]
            }
            """),
            "user-1",
            CancellationToken.None);

        Assert.True(result.IsSuccess);
        Assert.NotNull(result.Value);
        Assert.Empty(result.Value.Errors);
        Assert.NotNull(capturedCommand);
        Assert.Equal("video-1", capturedCommand.VideoId);
        Assert.Equal("https://www.youtube.com/watch?v=abc123", capturedCommand.Video.OriginalUrl);
        Assert.Equal(VideoOwnerType.Park, capturedCommand.Video.OwnerType);
        Assert.Equal("park-1", capturedCommand.Video.OwnerId);
        Assert.Equal("Titre existant", capturedCommand.Video.Title);
        Assert.Equal(TimeSpan.FromSeconds(95), capturedCommand.Video.Duration);
        Assert.Equal(new DateTime(2026, 6, 1, 10, 0, 0, DateTimeKind.Utc), capturedCommand.Video.PublishedAtUtc);
        Assert.Contains(capturedCommand.Video.Descriptions, static text => text.LanguageCode == "fr" && text.Value == "Nouvelle description française.");
        Assert.Contains(capturedCommand.Video.Descriptions, static text => text.LanguageCode == "en" && text.Value == "Existing English description.");
        context.VerifyAll();
    }

    [Fact]
    public async Task PreviewAsync_WhenVideoBelongsToAnotherPark_ShouldBlockApply()
    {
        Park park = ParkGraphUpsertProcessorVideosTests.CreatePark();
        Video foreign = ParkGraphUpsertProcessorVideosTests.CreateExistingVideo();
        foreign.OwnerId = "park-2";
        ParkGraphVideosTestContext context = ParkGraphUpsertProcessorVideosTests.CreateContext(park, apply: false, items: Array.Empty<ParkItem>());
        context.VideoRepository
            .Setup(repository => repository.GetByIdAsync("video-1", It.IsAny<CancellationToken>()))
            .ReturnsAsync(foreign);

        ApplicationResult<ParkGraphUpsertResult> result = await context.Processor.PreviewAsync(
            ParkGraphUpsertProcessorVideosTests.CreateRequest("""
            {
              "identity": { "parkId": "park-1" },
              "videos": [
                { "videoId": "video-1", "title": "Titre détourné" }
              ]
            }
            """),
            "user-1",
            CancellationToken.None);

        Assert.True(result.IsSuccess);
        Assert.NotNull(result.Value);
        Assert.False(result.Value.CanApply);
        Assert.Contains(result.Value.Errors, static error => error.Contains("n'appartient pas au parc cible", StringComparison.Ordinal));
        context.UpdateVideoHandler.Verify(handler => handler.HandleAsync(It.IsAny<UpdateVideoCommand>(), It.IsAny<CancellationToken>()), Times.Never);
        context.VerifyAll();
    }

    [Fact]
    public async Task PreviewAsync_WhenCreatingVideoWithInvalidUrl_ShouldBlockApply()
    {
        Park park = ParkGraphUpsertProcessorVideosTests.CreatePark();
        ParkGraphVideosTestContext context = ParkGraphUpsertProcessorVideosTests.CreateContext(park, apply: false, items: Array.Empty<ParkItem>());

        ApplicationResult<ParkGraphUpsertResult> result = await context.Processor.PreviewAsync(
            ParkGraphUpsertProcessorVideosTests.CreateRequest("""
            {
              "identity": { "parkId": "park-1" },
              "videos": [
                { "ownerKey": "park", "originalUrl": "pas-une-url" }
              ]
            }
            """),
            "user-1",
            CancellationToken.None);

        Assert.True(result.IsSuccess);
        Assert.NotNull(result.Value);
        Assert.False(result.Value.CanApply);
        Assert.Contains(result.Value.Errors, static error => error.Contains("originalUrl", StringComparison.Ordinal));
        context.CreateVideoHandler.Verify(handler => handler.HandleAsync(It.IsAny<CreateVideoCommand>(), It.IsAny<CancellationToken>()), Times.Never);
        context.VerifyAll();
    }

    [Fact]
    public async Task PreviewDeletion_WhenVideoBelongsToPark_ShouldReportDeletionWithoutDispatchingHandler()
    {
        Park park = ParkGraphUpsertProcessorVideosTests.CreatePark();
        Video existing = ParkGraphUpsertProcessorVideosTests.CreateExistingVideo();
        ParkGraphVideosTestContext context = ParkGraphUpsertProcessorVideosTests.CreateContext(park, apply: false);
        context.VideoRepository
            .Setup(repository => repository.GetByIdAsync("video-1", It.IsAny<CancellationToken>()))
            .ReturnsAsync(existing);

        ApplicationResult<ParkGraphUpsertResult> result = await context.Processor.PreviewAsync(
            ParkGraphUpsertProcessorVideosTests.CreateRequest("""
            {
              "identity": { "parkId": "park-1" },
              "suppr": [
                { "entityType": "Video", "id": "video-1" }
              ]
            }
            """),
            "user-1",
            CancellationToken.None);

        Assert.True(result.IsSuccess);
        Assert.NotNull(result.Value);
        Assert.True(result.Value.CanApply);
        ParkGraphUpsertChange change = Assert.Single(result.Value.Changes, static candidate => candidate.EntityType == "Video");
        Assert.Equal("Deleted", change.ChangeType);
        context.DeleteVideoHandler.Verify(handler => handler.HandleAsync(It.IsAny<DeleteVideoCommand>(), It.IsAny<CancellationToken>()), Times.Never);
        context.VerifyAll();
    }

    [Fact]
    public async Task ApplyDeletion_WhenVideoBelongsToItemOfPark_ShouldDispatchDeleteVideoCommand()
    {
        Park park = ParkGraphUpsertProcessorVideosTests.CreatePark();
        ParkItem item = ParkGraphUpsertProcessorVideosTests.CreateItem();
        Video existing = ParkGraphUpsertProcessorVideosTests.CreateExistingVideo();
        existing.OwnerType = VideoOwnerType.ParkItem;
        existing.OwnerId = "item-1";
        ParkGraphVideosTestContext context = ParkGraphUpsertProcessorVideosTests.CreateContext(park, apply: true);
        context.VideoRepository
            .Setup(repository => repository.GetByIdAsync("video-1", It.IsAny<CancellationToken>()))
            .ReturnsAsync(existing);
        context.ParkItemRepository
            .Setup(repository => repository.GetByIdAsync("item-1", true, It.IsAny<CancellationToken>()))
            .ReturnsAsync(item);
        context.DeleteVideoHandler
            .Setup(handler => handler.HandleAsync(It.IsAny<DeleteVideoCommand>(), It.IsAny<CancellationToken>()))
            .ReturnsAsync(ApplicationResult.Success());

        ApplicationResult<ParkGraphUpsertResult> result = await context.Processor.ApplyAsync(
            ParkGraphUpsertProcessorVideosTests.CreateRequest("""
            {
              "identity": { "parkId": "park-1" },
              "suppr": {
                "videos": [ "video-1" ]
              }
            }
            """),
            "user-1",
            CancellationToken.None);

        Assert.True(result.IsSuccess);
        Assert.NotNull(result.Value);
        Assert.Empty(result.Value.Errors);
        ParkGraphUpsertChange change = Assert.Single(result.Value.Changes, static candidate => candidate.EntityType == "Video");
        Assert.Equal("Deleted", change.ChangeType);
        context.DeleteVideoHandler.Verify(handler => handler.HandleAsync(It.Is<DeleteVideoCommand>(command => command.VideoId == "video-1"), It.IsAny<CancellationToken>()), Times.Once);
        context.VerifyAll();
    }

    [Fact]
    public async Task PreviewDeletion_WhenVideoBelongsToAnotherPark_ShouldRefuseDeletion()
    {
        Park park = ParkGraphUpsertProcessorVideosTests.CreatePark();
        Video foreign = ParkGraphUpsertProcessorVideosTests.CreateExistingVideo();
        foreign.OwnerId = "park-2";
        ParkGraphVideosTestContext context = ParkGraphUpsertProcessorVideosTests.CreateContext(park, apply: false);
        context.VideoRepository
            .Setup(repository => repository.GetByIdAsync("video-1", It.IsAny<CancellationToken>()))
            .ReturnsAsync(foreign);

        ApplicationResult<ParkGraphUpsertResult> result = await context.Processor.PreviewAsync(
            ParkGraphUpsertProcessorVideosTests.CreateRequest("""
            {
              "identity": { "parkId": "park-1" },
              "suppr": [
                { "entityType": "Video", "videoId": "video-1" }
              ]
            }
            """),
            "user-1",
            CancellationToken.None);

        Assert.True(result.IsSuccess);
        Assert.NotNull(result.Value);
        Assert.False(result.Value.CanApply);
        Assert.Contains(result.Value.Errors, static error => error.Contains("n'appartient pas au parc cible", StringComparison.Ordinal));
        context.DeleteVideoHandler.Verify(handler => handler.HandleAsync(It.IsAny<DeleteVideoCommand>(), It.IsAny<CancellationToken>()), Times.Never);
        context.VerifyAll();
    }

    [Fact]
    public async Task PreviewDeletion_WhenParkStillHasVideos_ShouldRefuseParkDeletion()
    {
        Park park = ParkGraphUpsertProcessorVideosTests.CreatePark();
        park.IsVisible = false;
        park.AdminReviewStatus = AdminReviewStatus.NotRelevant;
        Video existing = ParkGraphUpsertProcessorVideosTests.CreateExistingVideo();
        ParkGraphVideosTestContext context = ParkGraphUpsertProcessorVideosTests.CreateContext(park, apply: false, items: Array.Empty<ParkItem>());
        context.ParkZoneRepository
            .Setup(repository => repository.GetByParkIdAsync("park-1", It.IsAny<CancellationToken>()))
            .ReturnsAsync(Array.Empty<ParkZone>());
        context.ImageRepository
            .Setup(repository => repository.GetByOwnersAsync(ImageOwnerType.Park, It.IsAny<IReadOnlyCollection<string>>(), null, It.IsAny<CancellationToken>()))
            .ReturnsAsync(Array.Empty<Image>());
        context.CommentRepository
            .Setup(repository => repository.CountByTargetAsync(CommentTargetType.Park, "park-1", It.IsAny<CancellationToken>()))
            .ReturnsAsync(0L);
        context.VideoRepository
            .Setup(repository => repository.GetPageAsync(It.IsAny<int>(), It.IsAny<int>(), It.IsAny<VideoSearchCriteria>(), It.IsAny<CancellationToken>()))
            .ReturnsAsync(new PagedResult<Video>(new[] { existing }, 1, 100, 1));

        ApplicationResult<ParkGraphUpsertResult> result = await context.Processor.PreviewAsync(
            ParkGraphUpsertProcessorVideosTests.CreateRequest("""
            {
              "identity": { "parkId": "park-1" },
              "suppr": [
                { "entityType": "Park", "id": "park-1" }
              ]
            }
            """),
            "user-1",
            CancellationToken.None);

        Assert.True(result.IsSuccess);
        Assert.NotNull(result.Value);
        Assert.False(result.Value.CanApply);
        Assert.Contains(result.Value.Errors, static error => error.Contains("vidéo(s)", StringComparison.Ordinal));
        context.VerifyAll();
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

    private static ParkItem CreateItem()
    {
        return new ParkItem
        {
            Id = "item-1",
            ParkId = "park-1",
            Name = "Big Coaster",
            Category = ParkItemCategory.Attraction,
            Type = ParkItemType.RollerCoaster,
            IsVisible = true,
        };
    }

    private static Video CreateExistingVideo()
    {
        return new Video
        {
            Id = "video-1",
            OwnerType = VideoOwnerType.Park,
            OwnerId = "park-1",
            Type = VideoType.OnRide,
            OriginalUrl = "https://www.youtube.com/watch?v=abc123",
            CanonicalUrl = "https://www.youtube.com/watch?v=abc123",
            Title = "Titre existant",
            Description = "Description existante",
            Titles = new List<LocalizedText>
            {
                new LocalizedText("fr", "Titre existant"),
            },
            Descriptions = new List<LocalizedText>
            {
                new LocalizedText("fr", "Description française existante."),
                new LocalizedText("en", "Existing English description."),
            },
            LanguageCodes = new List<string> { "fr", "en" },
            IsPublished = true,
        };
    }

    private static ParkGraphUpsertRequest CreateRequest(string json)
    {
        using JsonDocument document = JsonDocument.Parse(json);
        return new ParkGraphUpsertRequest
        {
            TargetParkId = "park-1",
            CreateIfMissing = false,
            ReplaceCollections = false,
            Document = document.RootElement.Clone(),
            RawJson = json,
        };
    }

    private static ParkGraphVideosTestContext CreateContext(Park park, bool apply, IReadOnlyCollection<ParkItem>? items = null)
    {
        Mock<IParkRepository> parkRepository = new Mock<IParkRepository>(MockBehavior.Strict);
        parkRepository
            .Setup(repository => repository.GetByIdAsync("park-1", true, It.IsAny<CancellationToken>()))
            .ReturnsAsync(park);
        if (apply)
        {
            parkRepository
                .Setup(repository => repository.UpdateAsync("park-1", It.IsAny<Park>(), It.IsAny<CancellationToken>()))
                .ReturnsAsync((string _, Park value, CancellationToken _) => value);
        }

        Mock<IParkItemRepository> parkItemRepository = new Mock<IParkItemRepository>(MockBehavior.Strict);
        if (items is not null)
        {
            parkItemRepository
                .Setup(repository => repository.GetByParkIdAsync("park-1", true, It.IsAny<CancellationToken>()))
                .ReturnsAsync(items);
        }

        Mock<IParkZoneRepository> parkZoneRepository = new Mock<IParkZoneRepository>(MockBehavior.Strict);
        Mock<IImageRepository> imageRepository = new Mock<IImageRepository>(MockBehavior.Strict);
        Mock<ICommentRepository> commentRepository = new Mock<ICommentRepository>(MockBehavior.Strict);
        Mock<IVideoRepository> videoRepository = new Mock<IVideoRepository>(MockBehavior.Strict);
        Mock<ICommandHandler<CreateVideoCommand, ApplicationResult<Video>>> createVideoHandler = new Mock<ICommandHandler<CreateVideoCommand, ApplicationResult<Video>>>(MockBehavior.Strict);
        Mock<ICommandHandler<UpdateVideoCommand, ApplicationResult<Video>>> updateVideoHandler = new Mock<ICommandHandler<UpdateVideoCommand, ApplicationResult<Video>>>(MockBehavior.Strict);
        Mock<ICommandHandler<DeleteVideoCommand, ApplicationResult>> deleteVideoHandler = new Mock<ICommandHandler<DeleteVideoCommand, ApplicationResult>>(MockBehavior.Strict);

        Mock<ISearchProjectionWriter> searchProjectionWriter = new Mock<ISearchProjectionWriter>(MockBehavior.Strict);
        Mock<IPublicSeoUpdateNotifier> publicSeoUpdateNotifier = new Mock<IPublicSeoUpdateNotifier>(MockBehavior.Strict);
        if (apply)
        {
            searchProjectionWriter
                .Setup(writer => writer.UpsertAsync(SearchProjectionResourceTypes.Parks, "park-1", It.IsAny<CancellationToken>()))
                .Returns(Task.CompletedTask);
            publicSeoUpdateNotifier
                .Setup(notifier => notifier.NotifyAsync(It.IsAny<PublicSeoUpdate>(), It.IsAny<CancellationToken>()))
                .Returns(Task.CompletedTask);
        }

        Mock<IParkPricingRepository> parkPricingRepository = new Mock<IParkPricingRepository>(MockBehavior.Strict);
        parkPricingRepository
            .Setup(repository => repository.GetByParkIdAsync("park-1", It.IsAny<CancellationToken>()))
            .ReturnsAsync((global::AmusementPark.Core.Domain.Parks.ParkPricing?)null);

        Mock<IParkGraphUpsertHistoryRepository> historyRepository = new Mock<IParkGraphUpsertHistoryRepository>(MockBehavior.Strict);
        historyRepository
            .Setup(repository => repository.SaveAsync(It.IsAny<ParkGraphUpsertHistoryEntry>(), It.IsAny<CancellationToken>()))
            .Returns(Task.CompletedTask);

        ParkGraphUpsertProcessor processor = new ParkGraphUpsertProcessor(
            parkRepository.Object,
            parkZoneRepository.Object,
            parkItemRepository.Object,
            Mock.Of<IParkFounderRepository>(MockBehavior.Strict),
            Mock.Of<IParkOperatorRepository>(MockBehavior.Strict),
            Mock.Of<IAttractionManufacturerRepository>(MockBehavior.Strict),
            imageRepository.Object,
            Mock.Of<IRemoteImageImporter>(MockBehavior.Strict),
            searchProjectionWriter.Object,
            historyRepository.Object,
            publicSeoUpdateNotifier.Object,
            MeasurementConversionService.Instance,
            parkPricingRepository.Object,
            Mock.Of<IImageBinaryStorage>(MockBehavior.Strict),
            commentRepository: commentRepository.Object,
            videoRepository: videoRepository.Object,
            createVideoCommandHandler: createVideoHandler.Object,
            updateVideoCommandHandler: updateVideoHandler.Object,
            deleteVideoCommandHandler: deleteVideoHandler.Object);

        return new ParkGraphVideosTestContext(
            processor,
            parkRepository,
            parkItemRepository,
            parkZoneRepository,
            imageRepository,
            commentRepository,
            videoRepository,
            createVideoHandler,
            updateVideoHandler,
            deleteVideoHandler,
            searchProjectionWriter,
            historyRepository,
            publicSeoUpdateNotifier);
    }

}
