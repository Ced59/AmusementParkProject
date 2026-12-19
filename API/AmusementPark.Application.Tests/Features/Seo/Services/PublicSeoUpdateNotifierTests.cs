using AmusementPark.Application.Common.Results;
using AmusementPark.Application.Features.Images.Contracts;
using AmusementPark.Application.Features.Images.Ports;
using AmusementPark.Application.Features.ParkItems.Ports;
using AmusementPark.Application.Features.Parks.Ports;
using AmusementPark.Application.Features.ParkZones.Ports;
using AmusementPark.Application.Features.Seo.Models;
using AmusementPark.Application.Features.Seo.Ports;
using AmusementPark.Application.Features.Seo.Services;
using AmusementPark.Core.Domain.Images;
using AmusementPark.Core.Domain.Parks;
using AmusementPark.Core.Domain.Videos;
using AmusementPark.Core.Localization;
using Moq;
using Xunit;

namespace AmusementPark.Application.Tests.Features.Seo.Services;

public sealed class PublicSeoUpdateNotifierTests
{
    [Fact]
    public async Task ResolveAsync_WhenPublicItemSlugChanges_ShouldReturnOldAndNewItemUrls()
    {
        Mock<IParkRepository> parkRepository = new Mock<IParkRepository>(MockBehavior.Strict);
        Mock<IParkItemRepository> parkItemRepository = new Mock<IParkItemRepository>(MockBehavior.Strict);
        Mock<IParkZoneRepository> parkZoneRepository = new Mock<IParkZoneRepository>(MockBehavior.Strict);
        Mock<IImageRepository> imageRepository = CreateEmptyImageRepository();

        parkRepository
            .Setup(repository => repository.GetByIdsAsync(
                It.Is<IEnumerable<string>>(ids => ids.SequenceEqual(new[] { "park-1" })),
                It.IsAny<CancellationToken>()))
            .ReturnsAsync(new[]
            {
                new Park
                {
                    Id = "park-1",
                    Name = "Magic Park",
                    IsVisible = true,
                    AdminReviewStatus = AdminReviewStatus.Validated,
                },
            });
        parkZoneRepository
            .Setup(repository => repository.GetByParkIdAsync("park-1", It.IsAny<CancellationToken>()))
            .ReturnsAsync(Array.Empty<ParkZone>());

        PublicSeoUrlResolver resolver = new PublicSeoUrlResolver(
            parkItemRepository.Object,
            parkRepository.Object,
            parkZoneRepository.Object,
            imageRepository.Object);

        IReadOnlyCollection<string> urls = await resolver.ResolveAsync(
            new PublicSeoUpdate
            {
                PreviousParkItems = new[]
                {
                    CreateIndexableSnapshot("item-1", "park-1", "Old Name"),
                },
                CurrentParkItems = new[]
                {
                    CreateIndexableSnapshot("item-1", "park-1", "New Name"),
                },
            },
            new[] { "fr" },
            CancellationToken.None);

        Assert.Contains("/fr/park/park-1/magic-park", urls);
        Assert.DoesNotContain("/fr/park/park-1/magic-park/items", urls);
        Assert.Contains("/fr/park/park-1/magic-park/item/item-1/old-name", urls);
        Assert.Contains("/fr/park/park-1/magic-park/item/item-1/new-name", urls);
        Assert.DoesNotContain(urls, static url => url.EndsWith("/images", StringComparison.OrdinalIgnoreCase));
        Assert.DoesNotContain("/fr/parks", urls);
        parkRepository.VerifyAll();
        parkZoneRepository.VerifyAll();
        imageRepository.VerifyAll();
        parkItemRepository.VerifyNoOtherCalls();
    }

    [Fact]
    public async Task ResolveAsync_WhenPublicItemHasPublishedImage_ShouldNotReturnGalleryUrls()
    {
        Mock<IParkRepository> parkRepository = new Mock<IParkRepository>(MockBehavior.Strict);
        Mock<IParkItemRepository> parkItemRepository = new Mock<IParkItemRepository>(MockBehavior.Strict);
        Mock<IParkZoneRepository> parkZoneRepository = new Mock<IParkZoneRepository>(MockBehavior.Strict);
        Mock<IImageRepository> imageRepository = CreateImageRepository(
            CreateImage("image-item-1", ImageOwnerType.ParkItem, "item-1", ImageCategory.ParkItem),
            CreateImage("image-item-2", ImageOwnerType.ParkItem, "item-1", ImageCategory.ParkItem),
            CreateImage("image-item-3", ImageOwnerType.ParkItem, "item-1", ImageCategory.ParkItem));

        parkRepository
            .Setup(repository => repository.GetByIdsAsync(
                It.Is<IEnumerable<string>>(ids => ids.SequenceEqual(new[] { "park-1" })),
                It.IsAny<CancellationToken>()))
            .ReturnsAsync(new[]
            {
                new Park
                {
                    Id = "park-1",
                    Name = "Magic Park",
                    IsVisible = true,
                    AdminReviewStatus = AdminReviewStatus.Validated,
                },
            });
        parkZoneRepository
            .Setup(repository => repository.GetByParkIdAsync("park-1", It.IsAny<CancellationToken>()))
            .ReturnsAsync(Array.Empty<ParkZone>());

        PublicSeoUrlResolver resolver = new PublicSeoUrlResolver(
            parkItemRepository.Object,
            parkRepository.Object,
            parkZoneRepository.Object,
            imageRepository.Object);

        IReadOnlyCollection<string> urls = await resolver.ResolveAsync(
            new PublicSeoUpdate
            {
                CurrentParkItems = new[]
                {
                    CreateIndexableSnapshot("item-1", "park-1", "New Name"),
                },
            },
            new[] { "fr" },
            CancellationToken.None);

        Assert.Contains("/fr/park/park-1/magic-park", urls);
        Assert.Contains("/fr/park/park-1/magic-park/item/item-1/new-name", urls);
        Assert.DoesNotContain("/fr/park/park-1/magic-park/images", urls);
        Assert.DoesNotContain("/fr/park/park-1/magic-park/item/item-1/new-name/images", urls);
        parkRepository.VerifyAll();
        parkZoneRepository.VerifyAll();
        imageRepository.VerifyAll();
        parkItemRepository.VerifyNoOtherCalls();
    }

    [Fact]
    public async Task ResolveAsync_WhenPublicParkHasLifecycleDate_ShouldReturnParkHistoryUrl()
    {
        Mock<IParkRepository> parkRepository = new Mock<IParkRepository>(MockBehavior.Strict);
        Mock<IParkItemRepository> parkItemRepository = new Mock<IParkItemRepository>(MockBehavior.Strict);
        Mock<IParkZoneRepository> parkZoneRepository = new Mock<IParkZoneRepository>(MockBehavior.Strict);
        Mock<IImageRepository> imageRepository = CreateEmptyImageRepository();

        parkItemRepository
            .Setup(repository => repository.GetByParkIdAsync("park-1", true, It.IsAny<CancellationToken>()))
            .ReturnsAsync(Array.Empty<ParkItem>());
        parkZoneRepository
            .Setup(repository => repository.GetByParkIdAsync("park-1", It.IsAny<CancellationToken>()))
            .ReturnsAsync(Array.Empty<ParkZone>());

        PublicSeoUrlResolver resolver = new PublicSeoUrlResolver(
            parkItemRepository.Object,
            parkRepository.Object,
            parkZoneRepository.Object,
            imageRepository.Object);

        IReadOnlyCollection<string> urls = await resolver.ResolveAsync(
            new PublicSeoUpdate
            {
                CurrentParks = new[]
                {
                    new PublicSeoParkSnapshot(
                        "park-1",
                        "Magic Park",
                        true,
                        ParkStatus.Operating,
                        AdminReviewStatus.Validated,
                        null,
                        OpeningDate: new DateTime(1987, 5, 20)),
                },
            },
            new[] { "fr" },
            CancellationToken.None);

        Assert.Contains("/fr/park/park-1/magic-park", urls);
        Assert.Contains("/fr/park/park-1/magic-park/history", urls);
        parkRepository.VerifyNoOtherCalls();
        parkItemRepository.VerifyAll();
        parkZoneRepository.VerifyAll();
        imageRepository.VerifyAll();
    }

    [Fact]
    public async Task ResolveAsync_WhenParkUpdateHasClosedHistoryItemWithLifecycleDate_ShouldReturnItemHistoryUrls()
    {
        Mock<IParkRepository> parkRepository = new Mock<IParkRepository>(MockBehavior.Strict);
        Mock<IParkItemRepository> parkItemRepository = new Mock<IParkItemRepository>(MockBehavior.Strict);
        Mock<IParkZoneRepository> parkZoneRepository = new Mock<IParkZoneRepository>(MockBehavior.Strict);
        Mock<IImageRepository> imageRepository = CreateEmptyImageRepository();

        parkItemRepository
            .Setup(repository => repository.GetByParkIdAsync("park-1", true, It.IsAny<CancellationToken>()))
            .ReturnsAsync(new[]
            {
                new ParkItem
                {
                    Id = "item-1",
                    ParkId = "park-1",
                    Name = "Closed Ride",
                    IsVisible = true,
                    AdminReviewStatus = AdminReviewStatus.Validated,
                    AttractionDetails = new AttractionDetails
                    {
                        Status = ParkItemStatusNormalizer.ClosedDefinitively,
                        OpeningDateText = "juin 2020",
                    },
                },
            });
        parkZoneRepository
            .Setup(repository => repository.GetByParkIdAsync("park-1", It.IsAny<CancellationToken>()))
            .ReturnsAsync(Array.Empty<ParkZone>());

        PublicSeoUrlResolver resolver = new PublicSeoUrlResolver(
            parkItemRepository.Object,
            parkRepository.Object,
            parkZoneRepository.Object,
            imageRepository.Object);

        IReadOnlyCollection<string> urls = await resolver.ResolveAsync(
            new PublicSeoUpdate
            {
                CurrentParks = new[]
                {
                    new PublicSeoParkSnapshot(
                        "park-1",
                        "Magic Park",
                        true,
                        ParkStatus.Operating,
                        AdminReviewStatus.Validated,
                        null),
                },
            },
            new[] { "fr" },
            CancellationToken.None);

        Assert.Contains("/fr/park/park-1/magic-park/history", urls);
        Assert.Contains("/fr/park/park-1/magic-park/item/item-1/closed-ride/history", urls);
        Assert.DoesNotContain("/fr/park/park-1/magic-park/item/item-1/closed-ride", urls);
        parkRepository.VerifyNoOtherCalls();
        parkItemRepository.VerifyAll();
        parkZoneRepository.VerifyAll();
        imageRepository.VerifyAll();
    }

    [Fact]
    public async Task ResolveAsync_WhenClosedPublicParkHasLifecycleDate_ShouldReturnDetailAndHistoryUrls()
    {
        Mock<IParkRepository> parkRepository = new Mock<IParkRepository>(MockBehavior.Strict);
        Mock<IParkItemRepository> parkItemRepository = new Mock<IParkItemRepository>(MockBehavior.Strict);
        Mock<IParkZoneRepository> parkZoneRepository = new Mock<IParkZoneRepository>(MockBehavior.Strict);
        Mock<IImageRepository> imageRepository = CreateImageRepository();

        parkItemRepository
            .Setup(repository => repository.GetByParkIdAsync("park-1", true, It.IsAny<CancellationToken>()))
            .ReturnsAsync(Array.Empty<ParkItem>());
        parkZoneRepository
            .Setup(repository => repository.GetByParkIdAsync("park-1", It.IsAny<CancellationToken>()))
            .ReturnsAsync(Array.Empty<ParkZone>());

        PublicSeoUrlResolver resolver = new PublicSeoUrlResolver(
            parkItemRepository.Object,
            parkRepository.Object,
            parkZoneRepository.Object,
            imageRepository.Object);

        IReadOnlyCollection<string> urls = await resolver.ResolveAsync(
            new PublicSeoUpdate
            {
                CurrentParks = new[]
                {
                    new PublicSeoParkSnapshot(
                        "park-1",
                        "Closed Park",
                        true,
                        ParkStatus.ClosedDefinitively,
                        AdminReviewStatus.Validated,
                        null,
                        OpeningDate: new DateTime(1987, 5, 20)),
                },
            },
            new[] { "fr" },
            CancellationToken.None);

        Assert.Contains("/fr/park/park-1/closed-park/history", urls);
        Assert.Contains("/fr/park/park-1/closed-park", urls);
        parkRepository.VerifyNoOtherCalls();
        parkItemRepository.VerifyAll();
        parkZoneRepository.VerifyAll();
        imageRepository.VerifyAll();
    }

    [Fact]
    public async Task ResolveAsync_WhenPublicItemHasLifecycleDate_ShouldReturnItemAndParentParkHistoryUrls()
    {
        Mock<IParkRepository> parkRepository = new Mock<IParkRepository>(MockBehavior.Strict);
        Mock<IParkItemRepository> parkItemRepository = new Mock<IParkItemRepository>(MockBehavior.Strict);
        Mock<IParkZoneRepository> parkZoneRepository = new Mock<IParkZoneRepository>(MockBehavior.Strict);
        Mock<IImageRepository> imageRepository = CreateEmptyImageRepository();

        parkRepository
            .Setup(repository => repository.GetByIdsAsync(
                It.Is<IEnumerable<string>>(ids => ids.SequenceEqual(new[] { "park-1" })),
                It.IsAny<CancellationToken>()))
            .ReturnsAsync(new[]
            {
                new Park
                {
                    Id = "park-1",
                    Name = "Magic Park",
                    IsVisible = true,
                    AdminReviewStatus = AdminReviewStatus.Validated,
                },
            });
        parkZoneRepository
            .Setup(repository => repository.GetByParkIdAsync("park-1", It.IsAny<CancellationToken>()))
            .ReturnsAsync(Array.Empty<ParkZone>());

        PublicSeoUrlResolver resolver = new PublicSeoUrlResolver(
            parkItemRepository.Object,
            parkRepository.Object,
            parkZoneRepository.Object,
            imageRepository.Object);

        IReadOnlyCollection<string> urls = await resolver.ResolveAsync(
            new PublicSeoUpdate
            {
                CurrentParkItems = new[]
                {
                    new PublicSeoParkItemSnapshot(
                        "item-1",
                        "park-1",
                        null,
                        "Big Coaster",
                        true,
                        AdminReviewStatus.Validated,
                        null,
                        OpeningDate: new DateTime(2001, 4, 1)),
                },
            },
            new[] { "fr" },
            CancellationToken.None);

        Assert.Contains("/fr/park/park-1/magic-park/history", urls);
        Assert.Contains("/fr/park/park-1/magic-park/item/item-1/big-coaster/history", urls);
        parkRepository.VerifyAll();
        parkItemRepository.VerifyNoOtherCalls();
        parkZoneRepository.VerifyAll();
        imageRepository.VerifyAll();
    }

    [Fact]
    public async Task NotifyAsync_WhenIndexNowIsEnabled_ShouldScheduleSitemapRefreshAndSubmitImpactedUrls()
    {
        Mock<IParkRepository> parkRepository = new Mock<IParkRepository>(MockBehavior.Strict);
        Mock<IParkItemRepository> parkItemRepository = new Mock<IParkItemRepository>(MockBehavior.Strict);
        Mock<IParkZoneRepository> parkZoneRepository = new Mock<IParkZoneRepository>(MockBehavior.Strict);
        Mock<IImageRepository> imageRepository = CreateEmptyImageRepository();
        Mock<IPublicSeoContextProvider> contextProvider = new Mock<IPublicSeoContextProvider>(MockBehavior.Strict);
        Mock<ISeoSitemapSettingsRepository> settingsRepository = new Mock<ISeoSitemapSettingsRepository>(MockBehavior.Strict);
        Mock<IIndexNowSubmitter> indexNowSubmitter = new Mock<IIndexNowSubmitter>(MockBehavior.Strict);
        Mock<ISeoSitemapRefreshScheduler> refreshScheduler = new Mock<ISeoSitemapRefreshScheduler>(MockBehavior.Strict);

        parkRepository
            .Setup(repository => repository.GetByIdsAsync(
                It.Is<IEnumerable<string>>(ids => ids.SequenceEqual(new[] { "park-1" })),
                It.IsAny<CancellationToken>()))
            .ReturnsAsync(new[]
            {
                new Park
                {
                    Id = "park-1",
                    Name = "Magic Park",
                    IsVisible = true,
                    AdminReviewStatus = AdminReviewStatus.Validated,
                },
            });
        parkZoneRepository
            .Setup(repository => repository.GetByParkIdAsync("park-1", It.IsAny<CancellationToken>()))
            .ReturnsAsync(Array.Empty<ParkZone>());
        contextProvider
            .Setup(provider => provider.GetAsync(It.IsAny<CancellationToken>()))
            .ReturnsAsync(new PublicSeoContext("https://example.com/", new[] { "fr" }));
        settingsRepository
            .Setup(repository => repository.GetAsync(It.IsAny<CancellationToken>()))
            .ReturnsAsync(new SeoSitemapSettings
            {
                IsIndexNowEnabled = true,
                IndexNowKey = "key",
                IndexNowEndpoints = new[] { "https://api.indexnow.org/indexnow" },
            });
        refreshScheduler
            .Setup(scheduler => scheduler.RequestRefreshAsync(It.IsAny<CancellationToken>()))
            .Returns(Task.CompletedTask);
        indexNowSubmitter
            .Setup(submitter => submitter.SubmitAsync(
                It.Is<SeoSitemapSettings>(settings => settings.IsIndexNowEnabled),
                "https://example.com",
                It.Is<IReadOnlyCollection<string>>(urls =>
                    urls.Contains("https://example.com/fr/park/park-1/magic-park") &&
                    !urls.Contains("https://example.com/fr/park/park-1/magic-park/items") &&
                    urls.Contains("https://example.com/fr/park/park-1/magic-park/item/item-1/new-name")),
                It.IsAny<CancellationToken>()))
            .ReturnsAsync(new IndexNowSubmissionResult { WasRequested = true, IsEnabled = true, IsSuccess = true, SubmittedUrlCount = 2 });

        PublicSeoUrlResolver resolver = new PublicSeoUrlResolver(
            parkItemRepository.Object,
            parkRepository.Object,
            parkZoneRepository.Object,
            imageRepository.Object);
        PublicSeoUpdateNotifier notifier = new PublicSeoUpdateNotifier(
            resolver,
            contextProvider.Object,
            settingsRepository.Object,
            indexNowSubmitter.Object,
            refreshScheduler.Object);

        await notifier.NotifyAsync(
            new PublicSeoUpdate
            {
                CurrentParkItems = new[]
                {
                    CreateIndexableSnapshot("item-1", "park-1", "New Name"),
                },
            },
            CancellationToken.None);

        contextProvider.VerifyAll();
        parkRepository.VerifyAll();
        parkZoneRepository.VerifyAll();
        imageRepository.VerifyAll();
        settingsRepository.VerifyAll();
        refreshScheduler.VerifyAll();
        indexNowSubmitter.VerifyAll();
    }

    [Fact]
    public async Task NotifyAsync_WhenSitemapRefreshIsSuppressed_ShouldSubmitImpactedUrlsWithoutSchedulingRefresh()
    {
        Mock<IParkRepository> parkRepository = new Mock<IParkRepository>(MockBehavior.Strict);
        Mock<IParkItemRepository> parkItemRepository = new Mock<IParkItemRepository>(MockBehavior.Strict);
        Mock<IParkZoneRepository> parkZoneRepository = new Mock<IParkZoneRepository>(MockBehavior.Strict);
        Mock<IImageRepository> imageRepository = CreateEmptyImageRepository();
        Mock<IPublicSeoContextProvider> contextProvider = new Mock<IPublicSeoContextProvider>(MockBehavior.Strict);
        Mock<ISeoSitemapSettingsRepository> settingsRepository = new Mock<ISeoSitemapSettingsRepository>(MockBehavior.Strict);
        Mock<IIndexNowSubmitter> indexNowSubmitter = new Mock<IIndexNowSubmitter>(MockBehavior.Strict);
        Mock<ISeoSitemapRefreshScheduler> refreshScheduler = new Mock<ISeoSitemapRefreshScheduler>(MockBehavior.Strict);

        parkRepository
            .Setup(repository => repository.GetByIdsAsync(
                It.Is<IEnumerable<string>>(ids => ids.SequenceEqual(new[] { "park-1" })),
                It.IsAny<CancellationToken>()))
            .ReturnsAsync(new[]
            {
                new Park
                {
                    Id = "park-1",
                    Name = "Magic Park",
                    IsVisible = true,
                    AdminReviewStatus = AdminReviewStatus.Validated,
                },
            });
        parkZoneRepository
            .Setup(repository => repository.GetByParkIdAsync("park-1", It.IsAny<CancellationToken>()))
            .ReturnsAsync(Array.Empty<ParkZone>());
        contextProvider
            .Setup(provider => provider.GetAsync(It.IsAny<CancellationToken>()))
            .ReturnsAsync(new PublicSeoContext("https://example.com/", new[] { "fr" }));
        settingsRepository
            .Setup(repository => repository.GetAsync(It.IsAny<CancellationToken>()))
            .ReturnsAsync(new SeoSitemapSettings
            {
                IsIndexNowEnabled = true,
                IndexNowKey = "key",
                IndexNowEndpoints = new[] { "https://api.indexnow.org/indexnow" },
            });
        indexNowSubmitter
            .Setup(submitter => submitter.SubmitAsync(
                It.Is<SeoSitemapSettings>(settings => settings.IsIndexNowEnabled),
                "https://example.com",
                It.Is<IReadOnlyCollection<string>>(urls =>
                    urls.Contains("https://example.com/fr/park/park-1/magic-park") &&
                    !urls.Contains("https://example.com/fr/park/park-1/magic-park/items") &&
                    urls.Contains("https://example.com/fr/park/park-1/magic-park/item/item-1/new-name")),
                It.IsAny<CancellationToken>()))
            .ReturnsAsync(new IndexNowSubmissionResult { WasRequested = true, IsEnabled = true, IsSuccess = true, SubmittedUrlCount = 2 });

        PublicSeoUrlResolver resolver = new PublicSeoUrlResolver(
            parkItemRepository.Object,
            parkRepository.Object,
            parkZoneRepository.Object,
            imageRepository.Object);
        PublicSeoUpdateNotifier notifier = new PublicSeoUpdateNotifier(
            resolver,
            contextProvider.Object,
            settingsRepository.Object,
            indexNowSubmitter.Object,
            refreshScheduler.Object);

        await notifier.NotifyAsync(
            new PublicSeoUpdate
            {
                CurrentParkItems = new[]
                {
                    CreateIndexableSnapshot("item-1", "park-1", "New Name"),
                },
                SuppressSitemapRefresh = true,
            },
            CancellationToken.None);

        contextProvider.VerifyAll();
        parkRepository.VerifyAll();
        parkZoneRepository.VerifyAll();
        imageRepository.VerifyAll();
        settingsRepository.VerifyAll();
        refreshScheduler.VerifyNoOtherCalls();
        indexNowSubmitter.VerifyAll();
    }

    [Fact]
    public async Task NotifyAsync_WhenNoIndexNowUrlIsResolved_ShouldStillScheduleSitemapRefresh()
    {
        Mock<IParkRepository> parkRepository = new Mock<IParkRepository>(MockBehavior.Strict);
        Mock<IParkItemRepository> parkItemRepository = new Mock<IParkItemRepository>(MockBehavior.Strict);
        Mock<IParkZoneRepository> parkZoneRepository = new Mock<IParkZoneRepository>(MockBehavior.Strict);
        Mock<IImageRepository> imageRepository = new Mock<IImageRepository>(MockBehavior.Strict);
        Mock<IPublicSeoContextProvider> contextProvider = new Mock<IPublicSeoContextProvider>(MockBehavior.Strict);
        Mock<ISeoSitemapSettingsRepository> settingsRepository = new Mock<ISeoSitemapSettingsRepository>(MockBehavior.Strict);
        Mock<IIndexNowSubmitter> indexNowSubmitter = new Mock<IIndexNowSubmitter>(MockBehavior.Strict);
        Mock<ISeoSitemapRefreshScheduler> refreshScheduler = new Mock<ISeoSitemapRefreshScheduler>(MockBehavior.Strict);

        contextProvider
            .Setup(provider => provider.GetAsync(It.IsAny<CancellationToken>()))
            .ReturnsAsync(new PublicSeoContext("https://example.com/", new[] { "fr" }));
        refreshScheduler
            .Setup(scheduler => scheduler.RequestRefreshAsync(It.IsAny<CancellationToken>()))
            .Returns(Task.CompletedTask);

        PublicSeoUrlResolver resolver = new PublicSeoUrlResolver(
            parkItemRepository.Object,
            parkRepository.Object,
            parkZoneRepository.Object,
            imageRepository.Object);
        PublicSeoUpdateNotifier notifier = new PublicSeoUpdateNotifier(
            resolver,
            contextProvider.Object,
            settingsRepository.Object,
            indexNowSubmitter.Object,
            refreshScheduler.Object);

        await notifier.NotifyAsync(new PublicSeoUpdate(), CancellationToken.None);

        contextProvider.VerifyAll();
        refreshScheduler.VerifyAll();
        parkRepository.VerifyNoOtherCalls();
        parkItemRepository.VerifyNoOtherCalls();
        parkZoneRepository.VerifyNoOtherCalls();
        imageRepository.VerifyNoOtherCalls();
        settingsRepository.VerifyNoOtherCalls();
        indexNowSubmitter.VerifyNoOtherCalls();
    }

    [Fact]
    public async Task ResolveAsync_WhenZoneSnapshotNameChanges_ShouldReturnPreviousAndCurrentZoneUrls()
    {
        Mock<IParkRepository> parkRepository = new Mock<IParkRepository>(MockBehavior.Strict);
        Mock<IParkItemRepository> parkItemRepository = new Mock<IParkItemRepository>(MockBehavior.Strict);
        Mock<IParkZoneRepository> parkZoneRepository = new Mock<IParkZoneRepository>(MockBehavior.Strict);
        Mock<IImageRepository> imageRepository = CreateEmptyImageRepository();

        parkItemRepository
            .Setup(repository => repository.GetByParkIdAsync("park-1", true, It.IsAny<CancellationToken>()))
            .ReturnsAsync(new[]
            {
                new ParkItem
                {
                    Id = "item-1",
                    ParkId = "park-1",
                    ZoneId = "zone-1",
                    Name = "Big Coaster",
                    IsVisible = true,
                    AdminReviewStatus = AdminReviewStatus.Validated,
                },
                new ParkItem
                {
                    Id = "item-2",
                    ParkId = "park-1",
                    ZoneId = "zone-1",
                    Name = "Water Ride",
                    IsVisible = true,
                    AdminReviewStatus = AdminReviewStatus.Validated,
                },
                new ParkItem
                {
                    Id = "item-3",
                    ParkId = "park-1",
                    ZoneId = "zone-1",
                    Name = "Drop Tower",
                    IsVisible = true,
                    AdminReviewStatus = AdminReviewStatus.Validated,
                },
                new ParkItem
                {
                    Id = "item-4",
                    ParkId = "park-1",
                    ZoneId = "zone-1",
                    Name = "Haunted House",
                    IsVisible = true,
                    AdminReviewStatus = AdminReviewStatus.Validated,
                },
                new ParkItem
                {
                    Id = "item-5",
                    ParkId = "park-1",
                    ZoneId = "zone-1",
                    Name = "Ferris Wheel",
                    IsVisible = true,
                    AdminReviewStatus = AdminReviewStatus.Validated,
                },
                new ParkItem
                {
                    Id = "item-6",
                    ParkId = "park-1",
                    ZoneId = "zone-2",
                    Name = "Bumper Cars",
                    IsVisible = true,
                    AdminReviewStatus = AdminReviewStatus.Validated,
                },
                new ParkItem
                {
                    Id = "item-7",
                    ParkId = "park-1",
                    ZoneId = "zone-2",
                    Name = "Carousel",
                    IsVisible = true,
                    AdminReviewStatus = AdminReviewStatus.Validated,
                },
                new ParkItem
                {
                    Id = "item-8",
                    ParkId = "park-1",
                    ZoneId = "zone-2",
                    Name = "Train Ride",
                    IsVisible = true,
                    AdminReviewStatus = AdminReviewStatus.Validated,
                },
                new ParkItem
                {
                    Id = "item-9",
                    ParkId = "park-1",
                    ZoneId = "zone-2",
                    Name = "Pirate Ship",
                    IsVisible = true,
                    AdminReviewStatus = AdminReviewStatus.Validated,
                },
                new ParkItem
                {
                    Id = "item-10",
                    ParkId = "park-1",
                    ZoneId = "zone-2",
                    Name = "Log Flume",
                    IsVisible = true,
                    AdminReviewStatus = AdminReviewStatus.Validated,
                },
            });
        parkZoneRepository
            .Setup(repository => repository.GetByParkIdAsync("park-1", It.IsAny<CancellationToken>()))
            .ReturnsAsync(new[]
            {
                new ParkZone
                {
                    Id = "zone-1",
                    ParkId = "park-1",
                    Name = "New Zone",
                    IsVisible = true,
                    Descriptions = new List<LocalizedText>
                    {
                        new LocalizedText("fr", new string('a', 320)),
                    },
                },
                new ParkZone
                {
                    Id = "zone-2",
                    ParkId = "park-1",
                    Name = "Second Zone",
                    IsVisible = true,
                    Descriptions = new List<LocalizedText>
                    {
                        new LocalizedText("fr", new string('b', 320)),
                    },
                },
            });

        PublicSeoUrlResolver resolver = new PublicSeoUrlResolver(
            parkItemRepository.Object,
            parkRepository.Object,
            parkZoneRepository.Object,
            imageRepository.Object);

        IReadOnlyCollection<string> urls = await resolver.ResolveAsync(
            new PublicSeoUpdate
            {
                CurrentParks = new[]
                {
                    new PublicSeoParkSnapshot("park-1", "Magic Park", true, ParkStatus.Operating, AdminReviewStatus.Validated, null),
                },
                PreviousParkZones = new[]
                {
                    new PublicSeoParkZoneSnapshot("zone-1", "park-1", "Old Zone", true, new Dictionary<string, int> { ["fr"] = 320 }),
                },
                CurrentParkZones = new[]
                {
                    new PublicSeoParkZoneSnapshot("zone-1", "park-1", "New Zone", true, new Dictionary<string, int> { ["fr"] = 320 }),
                },
            },
            new[] { "fr" },
            CancellationToken.None);

        Assert.Contains("/fr/park/park-1/magic-park/zones", urls);
        Assert.Contains("/fr/park/park-1/magic-park/zone/zone-1/old-zone", urls);
        Assert.Contains("/fr/park/park-1/magic-park/zone/zone-1/new-zone", urls);
        parkRepository.VerifyNoOtherCalls();
        parkItemRepository.VerifyAll();
        parkZoneRepository.VerifyAll();
        imageRepository.VerifyAll();
    }

    [Fact]
    public async Task ResolveAsync_WhenSingleItemChangesInQualifyingZone_ShouldReturnZoneDetailAndListUrls()
    {
        Mock<IParkRepository> parkRepository = new Mock<IParkRepository>(MockBehavior.Strict);
        Mock<IParkItemRepository> parkItemRepository = new Mock<IParkItemRepository>(MockBehavior.Strict);
        Mock<IParkZoneRepository> parkZoneRepository = new Mock<IParkZoneRepository>(MockBehavior.Strict);
        Mock<IImageRepository> imageRepository = CreateEmptyImageRepository();

        parkRepository
            .Setup(repository => repository.GetByIdsAsync(
                It.Is<IEnumerable<string>>(ids => ids.SequenceEqual(new[] { "park-1" })),
                It.IsAny<CancellationToken>()))
            .ReturnsAsync(new[]
            {
                new Park
                {
                    Id = "park-1",
                    Name = "Magic Park",
                    IsVisible = true,
                    AdminReviewStatus = AdminReviewStatus.Validated,
                },
            });
        parkItemRepository
            .Setup(repository => repository.GetByParkIdAsync("park-1", true, It.IsAny<CancellationToken>()))
            .ReturnsAsync(new[]
            {
                CreatePublicZoneItem("item-1", "park-1", "zone-1", "Big Coaster"),
                CreatePublicZoneItem("item-2", "park-1", "zone-1", "Water Ride"),
                CreatePublicZoneItem("item-3", "park-1", "zone-1", "Drop Tower"),
                CreatePublicZoneItem("item-4", "park-1", "zone-1", "Haunted House"),
                CreatePublicZoneItem("item-5", "park-1", "zone-1", "Ferris Wheel"),
                CreatePublicZoneItem("item-6", "park-1", "zone-2", "Bumper Cars"),
                CreatePublicZoneItem("item-7", "park-1", "zone-2", "Carousel"),
                CreatePublicZoneItem("item-8", "park-1", "zone-2", "Train Ride"),
                CreatePublicZoneItem("item-9", "park-1", "zone-2", "Pirate Ship"),
                CreatePublicZoneItem("item-10", "park-1", "zone-2", "Log Flume"),
            });
        parkZoneRepository
            .Setup(repository => repository.GetByParkIdAsync("park-1", It.IsAny<CancellationToken>()))
            .ReturnsAsync(new[]
            {
                CreatePublicZone("zone-1", "park-1", "Adventure Zone"),
                CreatePublicZone("zone-2", "park-1", "Water Zone"),
            });

        PublicSeoUrlResolver resolver = new PublicSeoUrlResolver(
            parkItemRepository.Object,
            parkRepository.Object,
            parkZoneRepository.Object,
            imageRepository.Object);

        IReadOnlyCollection<string> urls = await resolver.ResolveAsync(
            new PublicSeoUpdate
            {
                CurrentParkItems = new[]
                {
                    CreateIndexableSnapshot("item-1", "park-1", "Big Coaster") with { ZoneId = "zone-1" },
                },
            },
            new[] { "fr" },
            CancellationToken.None);

        // L'eligibilite de la zone se calcule sur l'inventaire complet du
        // parc (cinq elements publics), pas sur le seul element modifie.
        Assert.Contains("/fr/park/park-1/magic-park/zone/zone-1/adventure-zone", urls);
        Assert.Contains("/fr/park/park-1/magic-park/zones", urls);
        // La zone non touchee par la modification n'est pas resoumise.
        Assert.DoesNotContain("/fr/park/park-1/magic-park/zone/zone-2/water-zone", urls);
        parkRepository.VerifyAll();
        parkItemRepository.VerifyAll();
        parkZoneRepository.VerifyAll();
        imageRepository.VerifyAll();
    }

    [Fact]
    public async Task ResolveAsync_WhenItemDeletionDropsZoneBelowThreshold_ShouldStillReturnZoneUrlsOnce()
    {
        Mock<IParkRepository> parkRepository = new Mock<IParkRepository>(MockBehavior.Strict);
        Mock<IParkItemRepository> parkItemRepository = new Mock<IParkItemRepository>(MockBehavior.Strict);
        Mock<IParkZoneRepository> parkZoneRepository = new Mock<IParkZoneRepository>(MockBehavior.Strict);
        Mock<IImageRepository> imageRepository = CreateEmptyImageRepository();

        parkRepository
            .Setup(repository => repository.GetByIdsAsync(
                It.Is<IEnumerable<string>>(ids => ids.SequenceEqual(new[] { "park-1" })),
                It.IsAny<CancellationToken>()))
            .ReturnsAsync(new[]
            {
                new Park
                {
                    Id = "park-1",
                    Name = "Magic Park",
                    IsVisible = true,
                    AdminReviewStatus = AdminReviewStatus.Validated,
                },
            });
        parkItemRepository
            .Setup(repository => repository.GetByParkIdAsync("park-1", true, It.IsAny<CancellationToken>()))
            .ReturnsAsync(new[]
            {
                CreatePublicZoneItem("item-1", "park-1", "zone-1", "Big Coaster"),
                CreatePublicZoneItem("item-2", "park-1", "zone-1", "Water Ride"),
                CreatePublicZoneItem("item-3", "park-1", "zone-1", "Drop Tower"),
                CreatePublicZoneItem("item-4", "park-1", "zone-1", "Haunted House"),
                CreatePublicZoneItem("item-6", "park-1", "zone-2", "Bumper Cars"),
                CreatePublicZoneItem("item-7", "park-1", "zone-2", "Carousel"),
                CreatePublicZoneItem("item-8", "park-1", "zone-2", "Train Ride"),
                CreatePublicZoneItem("item-9", "park-1", "zone-2", "Pirate Ship"),
                CreatePublicZoneItem("item-10", "park-1", "zone-2", "Log Flume"),
            });
        parkZoneRepository
            .Setup(repository => repository.GetByParkIdAsync("park-1", It.IsAny<CancellationToken>()))
            .ReturnsAsync(new[]
            {
                CreatePublicZone("zone-1", "park-1", "Adventure Zone"),
                CreatePublicZone("zone-2", "park-1", "Water Zone"),
            });

        PublicSeoUrlResolver resolver = new PublicSeoUrlResolver(
            parkItemRepository.Object,
            parkRepository.Object,
            parkZoneRepository.Object,
            imageRepository.Object);

        IReadOnlyCollection<string> urls = await resolver.ResolveAsync(
            new PublicSeoUpdate
            {
                PreviousParkItems = new[]
                {
                    CreateIndexableSnapshot("item-5", "park-1", "Ferris Wheel") with { ZoneId = "zone-1" },
                },
            },
            new[] { "fr" },
            CancellationToken.None);

        // L'element supprime ne figure plus dans l'inventaire courant (quatre
        // elements restants) mais son snapshot precedent complete le calcul :
        // l'ancienne URL de la zone est soumise une fois pour recrawl.
        Assert.Contains("/fr/park/park-1/magic-park/zone/zone-1/adventure-zone", urls);
        Assert.Contains("/fr/park/park-1/magic-park/zones", urls);
        parkRepository.VerifyAll();
        parkItemRepository.VerifyAll();
        parkZoneRepository.VerifyAll();
        imageRepository.VerifyAll();
    }

    [Fact]
    public async Task ResolveAsync_WhenItemMovesBetweenZones_ShouldReturnPreviousAndCurrentZoneUrls()
    {
        Mock<IParkRepository> parkRepository = new Mock<IParkRepository>(MockBehavior.Strict);
        Mock<IParkItemRepository> parkItemRepository = new Mock<IParkItemRepository>(MockBehavior.Strict);
        Mock<IParkZoneRepository> parkZoneRepository = new Mock<IParkZoneRepository>(MockBehavior.Strict);
        Mock<IImageRepository> imageRepository = CreateEmptyImageRepository();

        parkRepository
            .Setup(repository => repository.GetByIdsAsync(
                It.Is<IEnumerable<string>>(ids => ids.SequenceEqual(new[] { "park-1" })),
                It.IsAny<CancellationToken>()))
            .ReturnsAsync(new[]
            {
                new Park
                {
                    Id = "park-1",
                    Name = "Magic Park",
                    IsVisible = true,
                    AdminReviewStatus = AdminReviewStatus.Validated,
                },
            });
        parkItemRepository
            .Setup(repository => repository.GetByParkIdAsync("park-1", true, It.IsAny<CancellationToken>()))
            .ReturnsAsync(new[]
            {
                CreatePublicZoneItem("item-1", "park-1", "zone-1", "Big Coaster"),
                CreatePublicZoneItem("item-2", "park-1", "zone-1", "Water Ride"),
                CreatePublicZoneItem("item-3", "park-1", "zone-1", "Drop Tower"),
                CreatePublicZoneItem("item-4", "park-1", "zone-1", "Haunted House"),
                CreatePublicZoneItem("item-5", "park-1", "zone-2", "Ferris Wheel"),
                CreatePublicZoneItem("item-6", "park-1", "zone-2", "Bumper Cars"),
                CreatePublicZoneItem("item-7", "park-1", "zone-2", "Carousel"),
                CreatePublicZoneItem("item-8", "park-1", "zone-2", "Train Ride"),
                CreatePublicZoneItem("item-9", "park-1", "zone-2", "Pirate Ship"),
            });
        parkZoneRepository
            .Setup(repository => repository.GetByParkIdAsync("park-1", It.IsAny<CancellationToken>()))
            .ReturnsAsync(new[]
            {
                CreatePublicZone("zone-1", "park-1", "Adventure Zone"),
                CreatePublicZone("zone-2", "park-1", "Water Zone"),
            });

        PublicSeoUrlResolver resolver = new PublicSeoUrlResolver(
            parkItemRepository.Object,
            parkRepository.Object,
            parkZoneRepository.Object,
            imageRepository.Object);

        IReadOnlyCollection<string> urls = await resolver.ResolveAsync(
            new PublicSeoUpdate
            {
                PreviousParkItems = new[]
                {
                    CreateIndexableSnapshot("item-5", "park-1", "Ferris Wheel") with { ZoneId = "zone-1" },
                },
                CurrentParkItems = new[]
                {
                    CreateIndexableSnapshot("item-5", "park-1", "Ferris Wheel") with { ZoneId = "zone-2" },
                },
            },
            new[] { "fr" },
            CancellationToken.None);

        // L'element deplace figure deja dans l'inventaire courant sous la
        // zone 2, mais son appartenance precedente a la zone 1 doit compter
        // pour l'eligibilite de la zone 1 (cinq elements avec le snapshot) :
        // les deux zones touchees et la liste sont soumises.
        Assert.Contains("/fr/park/park-1/magic-park/zone/zone-1/adventure-zone", urls);
        Assert.Contains("/fr/park/park-1/magic-park/zone/zone-2/water-zone", urls);
        Assert.Contains("/fr/park/park-1/magic-park/zones", urls);
        parkRepository.VerifyAll();
        parkItemRepository.VerifyAll();
        parkZoneRepository.VerifyAll();
        imageRepository.VerifyAll();
    }

    [Fact]
    public async Task ResolveAsync_WhenSingleItemChangesInZoneBelowThreshold_ShouldNotReturnZoneUrls()
    {
        Mock<IParkRepository> parkRepository = new Mock<IParkRepository>(MockBehavior.Strict);
        Mock<IParkItemRepository> parkItemRepository = new Mock<IParkItemRepository>(MockBehavior.Strict);
        Mock<IParkZoneRepository> parkZoneRepository = new Mock<IParkZoneRepository>(MockBehavior.Strict);
        Mock<IImageRepository> imageRepository = CreateEmptyImageRepository();

        parkRepository
            .Setup(repository => repository.GetByIdsAsync(
                It.Is<IEnumerable<string>>(ids => ids.SequenceEqual(new[] { "park-1" })),
                It.IsAny<CancellationToken>()))
            .ReturnsAsync(new[]
            {
                new Park
                {
                    Id = "park-1",
                    Name = "Magic Park",
                    IsVisible = true,
                    AdminReviewStatus = AdminReviewStatus.Validated,
                },
            });
        parkItemRepository
            .Setup(repository => repository.GetByParkIdAsync("park-1", true, It.IsAny<CancellationToken>()))
            .ReturnsAsync(new[]
            {
                CreatePublicZoneItem("item-1", "park-1", "zone-1", "Big Coaster"),
                CreatePublicZoneItem("item-2", "park-1", "zone-1", "Water Ride"),
                CreatePublicZoneItem("item-3", "park-1", "zone-1", "Drop Tower"),
                CreatePublicZoneItem("item-6", "park-1", "zone-2", "Bumper Cars"),
                CreatePublicZoneItem("item-7", "park-1", "zone-2", "Carousel"),
                CreatePublicZoneItem("item-8", "park-1", "zone-2", "Train Ride"),
                CreatePublicZoneItem("item-9", "park-1", "zone-2", "Pirate Ship"),
                CreatePublicZoneItem("item-10", "park-1", "zone-2", "Log Flume"),
            });
        parkZoneRepository
            .Setup(repository => repository.GetByParkIdAsync("park-1", It.IsAny<CancellationToken>()))
            .ReturnsAsync(new[]
            {
                CreatePublicZone("zone-1", "park-1", "Adventure Zone"),
                CreatePublicZone("zone-2", "park-1", "Water Zone"),
            });

        PublicSeoUrlResolver resolver = new PublicSeoUrlResolver(
            parkItemRepository.Object,
            parkRepository.Object,
            parkZoneRepository.Object,
            imageRepository.Object);

        IReadOnlyCollection<string> urls = await resolver.ResolveAsync(
            new PublicSeoUpdate
            {
                CurrentParkItems = new[]
                {
                    CreateIndexableSnapshot("item-4", "park-1", "Haunted House") with { ZoneId = "zone-1" },
                },
            },
            new[] { "fr" },
            CancellationToken.None);

        // Quatre elements au total dans la zone touchee : sous le seuil de
        // cinq, ni le detail ni la liste (une seule zone eligible) ne sortent.
        Assert.DoesNotContain("/fr/park/park-1/magic-park/zone/zone-1/adventure-zone", urls);
        Assert.DoesNotContain("/fr/park/park-1/magic-park/zones", urls);
        parkRepository.VerifyAll();
        parkItemRepository.VerifyAll();
        parkZoneRepository.VerifyAll();
        imageRepository.VerifyAll();
    }

    private static ParkItem CreatePublicZoneItem(string id, string parkId, string zoneId, string name)
    {
        return new ParkItem
        {
            Id = id,
            ParkId = parkId,
            ZoneId = zoneId,
            Name = name,
            IsVisible = true,
            AdminReviewStatus = AdminReviewStatus.Validated,
        };
    }

    private static ParkZone CreatePublicZone(string id, string parkId, string name)
    {
        return new ParkZone
        {
            Id = id,
            ParkId = parkId,
            Name = name,
            IsVisible = true,
            Descriptions = new List<LocalizedText>
            {
                new LocalizedText("fr", new string('a', 320)),
            },
        };
    }

    [Fact]
    public async Task ResolveAsync_WhenPublishedParkVideoChanges_ShouldReturnParkVideoListAndWatchUrls()
    {
        Mock<IParkRepository> parkRepository = new Mock<IParkRepository>(MockBehavior.Strict);
        Mock<IParkItemRepository> parkItemRepository = new Mock<IParkItemRepository>(MockBehavior.Strict);
        Mock<IParkZoneRepository> parkZoneRepository = new Mock<IParkZoneRepository>(MockBehavior.Strict);
        Mock<IImageRepository> imageRepository = new Mock<IImageRepository>(MockBehavior.Strict);

        parkRepository
            .Setup(repository => repository.GetByIdsAsync(
                It.Is<IEnumerable<string>>(ids => ids.SequenceEqual(new[] { "park-1" })),
                It.IsAny<CancellationToken>()))
            .ReturnsAsync(new[]
            {
                new Park
                {
                    Id = "park-1",
                    Name = "Magic Park",
                    IsVisible = true,
                    AdminReviewStatus = AdminReviewStatus.Validated,
                },
            });

        PublicSeoUrlResolver resolver = new PublicSeoUrlResolver(
            parkItemRepository.Object,
            parkRepository.Object,
            parkZoneRepository.Object,
            imageRepository.Object);

        IReadOnlyCollection<string> urls = await resolver.ResolveAsync(
            new PublicSeoUpdate
            {
                CurrentVideos = new[]
                {
                    new PublicSeoVideoSnapshot("video-1", VideoOwnerType.Park, "park-1", "Front Row Ride", true, null),
                },
            },
            new[] { "fr" },
            CancellationToken.None);

        Assert.Contains("/fr/park/park-1/magic-park", urls);
        Assert.Contains("/fr/park/park-1/magic-park/videos", urls);
        Assert.Contains("/fr/park/park-1/magic-park/videos/video-1/front-row-ride", urls);
        parkRepository.VerifyAll();
        parkItemRepository.VerifyNoOtherCalls();
        parkZoneRepository.VerifyNoOtherCalls();
        imageRepository.VerifyNoOtherCalls();
    }

    [Fact]
    public async Task ResolveAsync_WhenPublishedParkVideoTargetsOneLanguage_ShouldReturnOnlyMatchingVideoUrls()
    {
        Mock<IParkRepository> parkRepository = new Mock<IParkRepository>(MockBehavior.Strict);
        Mock<IParkItemRepository> parkItemRepository = new Mock<IParkItemRepository>(MockBehavior.Strict);
        Mock<IParkZoneRepository> parkZoneRepository = new Mock<IParkZoneRepository>(MockBehavior.Strict);
        Mock<IImageRepository> imageRepository = new Mock<IImageRepository>(MockBehavior.Strict);

        parkRepository
            .Setup(repository => repository.GetByIdsAsync(
                It.Is<IEnumerable<string>>(ids => ids.SequenceEqual(new[] { "park-1" })),
                It.IsAny<CancellationToken>()))
            .ReturnsAsync(new[]
            {
                new Park
                {
                    Id = "park-1",
                    Name = "Magic Park",
                    IsVisible = true,
                    AdminReviewStatus = AdminReviewStatus.Validated,
                },
            });

        PublicSeoUrlResolver resolver = new PublicSeoUrlResolver(
            parkItemRepository.Object,
            parkRepository.Object,
            parkZoneRepository.Object,
            imageRepository.Object);

        IReadOnlyCollection<string> urls = await resolver.ResolveAsync(
            new PublicSeoUpdate
            {
                CurrentVideos = new[]
                {
                    new PublicSeoVideoSnapshot("video-1", VideoOwnerType.Park, "park-1", "Front Row Ride", true, null)
                    {
                        LanguageCodes = new[] { "fr" },
                    },
                },
            },
            new[] { "fr", "en" },
            CancellationToken.None);

        Assert.Contains("/fr/park/park-1/magic-park/videos", urls);
        Assert.Contains("/fr/park/park-1/magic-park/videos/video-1/front-row-ride", urls);
        Assert.DoesNotContain("/en/park/park-1/magic-park/videos", urls);
        Assert.DoesNotContain("/en/park/park-1/magic-park/videos/video-1/front-row-ride", urls);
        parkRepository.VerifyAll();
        parkItemRepository.VerifyNoOtherCalls();
        parkZoneRepository.VerifyNoOtherCalls();
        imageRepository.VerifyNoOtherCalls();
    }

    [Fact]
    public async Task ResolveAsync_WhenPublishedParkItemVideoChanges_ShouldReturnParkItemVideoListAndWatchUrls()
    {
        Mock<IParkRepository> parkRepository = new Mock<IParkRepository>(MockBehavior.Strict);
        Mock<IParkItemRepository> parkItemRepository = new Mock<IParkItemRepository>(MockBehavior.Strict);
        Mock<IParkZoneRepository> parkZoneRepository = new Mock<IParkZoneRepository>(MockBehavior.Strict);
        Mock<IImageRepository> imageRepository = CreateEmptyImageRepository();

        parkItemRepository
            .Setup(repository => repository.GetByIdsAsync(
                It.Is<IReadOnlyCollection<string>>(ids => ids.SequenceEqual(new[] { "item-1" })),
                It.IsAny<CancellationToken>()))
            .ReturnsAsync(new[]
            {
                new ParkItem
                {
                    Id = "item-1",
                    ParkId = "park-1",
                    Name = "Big Coaster",
                    Category = ParkItemCategory.Attraction,
                    Type = ParkItemType.RollerCoaster,
                    IsVisible = true,
                    AdminReviewStatus = AdminReviewStatus.Validated,
                    Descriptions = new List<LocalizedText> { new LocalizedText("fr", new string('a', 320)) },
                    AttractionDetails = new AttractionDetails { HeightInMeters = 30d },
                },
            });
        parkRepository
            .Setup(repository => repository.GetByIdsAsync(
                It.Is<IEnumerable<string>>(ids => ids.SequenceEqual(new[] { "park-1" })),
                It.IsAny<CancellationToken>()))
            .ReturnsAsync(new[]
            {
                new Park
                {
                    Id = "park-1",
                    Name = "Magic Park",
                    IsVisible = true,
                    AdminReviewStatus = AdminReviewStatus.Validated,
                },
            });

        PublicSeoUrlResolver resolver = new PublicSeoUrlResolver(
            parkItemRepository.Object,
            parkRepository.Object,
            parkZoneRepository.Object,
            imageRepository.Object);

        IReadOnlyCollection<string> urls = await resolver.ResolveAsync(
            new PublicSeoUpdate
            {
                CurrentVideos = new[]
                {
                    new PublicSeoVideoSnapshot("video-1", VideoOwnerType.ParkItem, "item-1", "Front Row Ride", true, null),
                },
            },
            new[] { "fr" },
            CancellationToken.None);

        Assert.Contains("/fr/park/park-1/magic-park", urls);
        Assert.Contains("/fr/park/park-1/magic-park/item/item-1/big-coaster", urls);
        Assert.Contains("/fr/park/park-1/magic-park/item/item-1/big-coaster/videos", urls);
        Assert.Contains("/fr/park/park-1/magic-park/item/item-1/big-coaster/videos/video-1/front-row-ride", urls);
        parkRepository.VerifyAll();
        parkItemRepository.VerifyAll();
        parkZoneRepository.VerifyNoOtherCalls();
        imageRepository.VerifyAll();
    }

    [Fact]
    public async Task ResolveAsync_WhenPublishedParkItemVideoTargetsOneLanguage_ShouldReturnOnlyMatchingVideoUrls()
    {
        Mock<IParkRepository> parkRepository = new Mock<IParkRepository>(MockBehavior.Strict);
        Mock<IParkItemRepository> parkItemRepository = new Mock<IParkItemRepository>(MockBehavior.Strict);
        Mock<IParkZoneRepository> parkZoneRepository = new Mock<IParkZoneRepository>(MockBehavior.Strict);
        Mock<IImageRepository> imageRepository = CreateEmptyImageRepository();

        parkItemRepository
            .Setup(repository => repository.GetByIdsAsync(
                It.Is<IReadOnlyCollection<string>>(ids => ids.SequenceEqual(new[] { "item-1" })),
                It.IsAny<CancellationToken>()))
            .ReturnsAsync(new[]
            {
                new ParkItem
                {
                    Id = "item-1",
                    ParkId = "park-1",
                    Name = "Big Coaster",
                    Category = ParkItemCategory.Attraction,
                    Type = ParkItemType.RollerCoaster,
                    IsVisible = true,
                    AdminReviewStatus = AdminReviewStatus.Validated,
                    Descriptions = new List<LocalizedText> { new LocalizedText("fr", new string('a', 320)) },
                    AttractionDetails = new AttractionDetails { HeightInMeters = 30d },
                },
            });
        parkRepository
            .Setup(repository => repository.GetByIdsAsync(
                It.Is<IEnumerable<string>>(ids => ids.SequenceEqual(new[] { "park-1" })),
                It.IsAny<CancellationToken>()))
            .ReturnsAsync(new[]
            {
                new Park
                {
                    Id = "park-1",
                    Name = "Magic Park",
                    IsVisible = true,
                    AdminReviewStatus = AdminReviewStatus.Validated,
                },
            });

        PublicSeoUrlResolver resolver = new PublicSeoUrlResolver(
            parkItemRepository.Object,
            parkRepository.Object,
            parkZoneRepository.Object,
            imageRepository.Object);

        IReadOnlyCollection<string> urls = await resolver.ResolveAsync(
            new PublicSeoUpdate
            {
                CurrentVideos = new[]
                {
                    new PublicSeoVideoSnapshot("video-1", VideoOwnerType.ParkItem, "item-1", "Front Row Ride", true, null)
                    {
                        LanguageCodes = new[] { "fr" },
                    },
                },
            },
            new[] { "fr", "en" },
            CancellationToken.None);

        Assert.Contains("/fr/park/park-1/magic-park/item/item-1/big-coaster/videos", urls);
        Assert.Contains("/fr/park/park-1/magic-park/item/item-1/big-coaster/videos/video-1/front-row-ride", urls);
        Assert.DoesNotContain("/en/park/park-1/magic-park/item/item-1/big-coaster/videos", urls);
        Assert.DoesNotContain("/en/park/park-1/magic-park/item/item-1/big-coaster/videos/video-1/front-row-ride", urls);
        parkRepository.VerifyAll();
        parkItemRepository.VerifyAll();
        parkZoneRepository.VerifyNoOtherCalls();
        imageRepository.VerifyAll();
    }

    [Fact]
    public async Task ResolveAsync_WhenPublishedParkImageChanges_ShouldReturnParkUrlWithoutGalleryUrl()
    {
        Mock<IParkRepository> parkRepository = new Mock<IParkRepository>(MockBehavior.Strict);
        Mock<IParkItemRepository> parkItemRepository = new Mock<IParkItemRepository>(MockBehavior.Strict);
        Mock<IParkZoneRepository> parkZoneRepository = new Mock<IParkZoneRepository>(MockBehavior.Strict);
        Mock<IImageRepository> imageRepository = new Mock<IImageRepository>(MockBehavior.Strict);
        parkRepository
            .Setup(repository => repository.GetByIdsAsync(
                It.Is<IEnumerable<string>>(ids => ids.SequenceEqual(new[] { "park-1" })),
                It.IsAny<CancellationToken>()))
            .ReturnsAsync(new[]
            {
                new Park
                {
                    Id = "park-1",
                    Name = "Magic Park",
                    IsVisible = true,
                    AdminReviewStatus = AdminReviewStatus.Validated,
                },
            });

        PublicSeoUrlResolver resolver = new PublicSeoUrlResolver(
            parkItemRepository.Object,
            parkRepository.Object,
            parkZoneRepository.Object,
            imageRepository.Object);

        IReadOnlyCollection<string> urls = await resolver.ResolveAsync(
            new PublicSeoUpdate
            {
                CurrentImages = new[]
                {
                    new PublicSeoImageSnapshot(
                        "image-1",
                        ImageOwnerType.Park,
                        "park-1",
                        ImageCategory.Park,
                        true),
                },
            },
            new[] { "fr" },
            CancellationToken.None);

        Assert.Contains("/fr/park/park-1/magic-park", urls);
        Assert.DoesNotContain("/fr/park/park-1/magic-park/images", urls);
        parkRepository.VerifyAll();
        parkItemRepository.VerifyNoOtherCalls();
        parkZoneRepository.VerifyNoOtherCalls();
        imageRepository.VerifyNoOtherCalls();
    }

    [Fact]
    public async Task ResolveAsync_WhenItemIsBelowValueThreshold_ShouldNotReturnItemDetailUrl()
    {
        Mock<IParkRepository> parkRepository = new Mock<IParkRepository>(MockBehavior.Strict);
        Mock<IParkItemRepository> parkItemRepository = new Mock<IParkItemRepository>(MockBehavior.Strict);
        Mock<IParkZoneRepository> parkZoneRepository = new Mock<IParkZoneRepository>(MockBehavior.Strict);
        Mock<IImageRepository> imageRepository = CreateEmptyImageRepository();
        parkRepository
            .Setup(repository => repository.GetByIdsAsync(It.IsAny<IEnumerable<string>>(), It.IsAny<CancellationToken>()))
            .ReturnsAsync(new[]
            {
                new Park { Id = "park-1", Name = "Magic Park", IsVisible = true, AdminReviewStatus = AdminReviewStatus.Validated },
            });
        parkZoneRepository
            .Setup(repository => repository.GetByParkIdAsync("park-1", It.IsAny<CancellationToken>()))
            .ReturnsAsync(Array.Empty<ParkZone>());
        PublicSeoUrlResolver resolver = new PublicSeoUrlResolver(
            parkItemRepository.Object,
            parkRepository.Object,
            parkZoneRepository.Object,
            imageRepository.Object);

        IReadOnlyCollection<string> urls = await resolver.ResolveAsync(
            new PublicSeoUpdate
            {
                CurrentParkItems = new[]
                {
                    CreateIndexableSnapshot("item-1", "park-1", "Main Restaurant", ParkItemCategory.Restaurant),
                },
            },
            new[] { "fr", "en" },
            CancellationToken.None);

        Assert.Contains("/fr/park/park-1/magic-park", urls);
        Assert.DoesNotContain("/fr/park/park-1/magic-park/items", urls);
        Assert.DoesNotContain(urls, static url => url.Contains("/item/item-1/", StringComparison.Ordinal));
    }

    [Fact]
    public async Task ResolveAsync_WhenItemDescriptionIsLongEnoughInOneLanguageOnly_ShouldReturnOnlyThatLanguageDetailUrl()
    {
        Mock<IParkRepository> parkRepository = new Mock<IParkRepository>(MockBehavior.Strict);
        Mock<IParkItemRepository> parkItemRepository = new Mock<IParkItemRepository>(MockBehavior.Strict);
        Mock<IParkZoneRepository> parkZoneRepository = new Mock<IParkZoneRepository>(MockBehavior.Strict);
        Mock<IImageRepository> imageRepository = CreateEmptyImageRepository();
        parkRepository
            .Setup(repository => repository.GetByIdsAsync(It.IsAny<IEnumerable<string>>(), It.IsAny<CancellationToken>()))
            .ReturnsAsync(new[]
            {
                new Park { Id = "park-1", Name = "Magic Park", IsVisible = true, AdminReviewStatus = AdminReviewStatus.Validated },
            });
        parkZoneRepository
            .Setup(repository => repository.GetByParkIdAsync("park-1", It.IsAny<CancellationToken>()))
            .ReturnsAsync(Array.Empty<ParkZone>());
        PublicSeoUrlResolver resolver = new PublicSeoUrlResolver(
            parkItemRepository.Object,
            parkRepository.Object,
            parkZoneRepository.Object,
            imageRepository.Object);
        PublicSeoParkItemSnapshot snapshot = CreateIndexableSnapshot("item-1", "park-1", "Big Coaster") with
        {
            DescriptionLengthByLanguage = new Dictionary<string, int> { ["fr"] = 320, ["en"] = 120 },
        };

        IReadOnlyCollection<string> urls = await resolver.ResolveAsync(
            new PublicSeoUpdate { CurrentParkItems = new[] { snapshot } },
            new[] { "fr", "en" },
            CancellationToken.None);

        Assert.Contains("/fr/park/park-1/magic-park/item/item-1/big-coaster", urls);
        Assert.DoesNotContain("/en/park/park-1/magic-park/item/item-1/big-coaster", urls);
    }

    [Fact]
    public void FromParkItem_ShouldCaptureValueSignals()
    {
        ParkItem item = new ParkItem
        {
            Id = "item-1",
            ParkId = "park-1",
            Name = "Big Coaster",
            Category = ParkItemCategory.Attraction,
            Type = ParkItemType.RollerCoaster,
            IsVisible = true,
            AdminReviewStatus = AdminReviewStatus.Validated,
            Descriptions = new List<LocalizedText>
            {
                new LocalizedText("fr", "<p>" + new string('a', 320) + "</p>"),
                new LocalizedText("en", "short"),
            },
            AttractionDetails = new AttractionDetails { SpeedInKmH = 90d },
        };

        PublicSeoParkItemSnapshot? snapshot = PublicSeoParkItemSnapshot.FromParkItem(item);

        Assert.NotNull(snapshot);
        Assert.Equal(ParkItemCategory.Attraction, snapshot!.Category);
        Assert.True(snapshot.IsPublishable);
        Assert.True(snapshot.HasTechnicalCharacteristics);
        Assert.Equal(320, snapshot.DescriptionLengthByLanguage!["fr"]);
        Assert.Equal(5, snapshot.DescriptionLengthByLanguage["en"]);
    }

    [Theory]
    [InlineData(320, true)]
    [InlineData(120, false)]
    public async Task ResolveAsync_WhenLastPublishedItemPhotoIsRemovedAndItemHasNoTechnicalCharacteristics_ShouldSubmitFormerDetailUrlOnce(
        int descriptionLength,
        bool expectedDetailUrl)
    {
        Mock<IParkRepository> parkRepository = new Mock<IParkRepository>(MockBehavior.Strict);
        Mock<IParkItemRepository> parkItemRepository = new Mock<IParkItemRepository>(MockBehavior.Strict);
        Mock<IParkZoneRepository> parkZoneRepository = new Mock<IParkZoneRepository>(MockBehavior.Strict);
        Mock<IImageRepository> imageRepository = CreateEmptyImageRepository();
        parkItemRepository
            .Setup(repository => repository.GetByIdsAsync(
                It.Is<IReadOnlyCollection<string>>(ids => ids.SequenceEqual(new[] { "item-1" })),
                It.IsAny<CancellationToken>()))
            .ReturnsAsync(new[]
            {
                new ParkItem
                {
                    Id = "item-1",
                    ParkId = "park-1",
                    Name = "Big Coaster",
                    Category = ParkItemCategory.Attraction,
                    Type = ParkItemType.RollerCoaster,
                    IsVisible = true,
                    AdminReviewStatus = AdminReviewStatus.Validated,
                    Descriptions = new List<LocalizedText> { new LocalizedText("fr", new string('a', descriptionLength)) },
                    AttractionDetails = new AttractionDetails(),
                },
            });
        parkRepository
            .Setup(repository => repository.GetByIdsAsync(
                It.Is<IEnumerable<string>>(ids => ids.SequenceEqual(new[] { "park-1" })),
                It.IsAny<CancellationToken>()))
            .ReturnsAsync(new[]
            {
                new Park
                {
                    Id = "park-1",
                    Name = "Magic Park",
                    IsVisible = true,
                    AdminReviewStatus = AdminReviewStatus.Validated,
                },
            });
        PublicSeoUrlResolver resolver = new PublicSeoUrlResolver(
            parkItemRepository.Object,
            parkRepository.Object,
            parkZoneRepository.Object,
            imageRepository.Object);

        IReadOnlyCollection<string> urls = await resolver.ResolveAsync(
            new PublicSeoUpdate
            {
                PreviousImages = new[]
                {
                    new PublicSeoImageSnapshot("image-1", ImageOwnerType.ParkItem, "item-1", ImageCategory.ParkItem, true),
                },
            },
            new[] { "fr", "en" },
            CancellationToken.None);

        Assert.Equal(
            expectedDetailUrl,
            urls.Contains("/fr/park/park-1/magic-park/item/item-1/big-coaster"));
        Assert.DoesNotContain("/en/park/park-1/magic-park/item/item-1/big-coaster", urls);
        parkRepository.VerifyAll();
        parkItemRepository.VerifyAll();
        parkZoneRepository.VerifyNoOtherCalls();
        imageRepository.VerifyAll();
    }

    private static PublicSeoParkItemSnapshot CreateIndexableSnapshot(
        string id,
        string parkId,
        string name,
        ParkItemCategory category = ParkItemCategory.Attraction)
    {
        return new PublicSeoParkItemSnapshot(
            id,
            parkId,
            null,
            name,
            true,
            AdminReviewStatus.Validated,
            null,
            Category: category,
            IsPublishable: true,
            HasTechnicalCharacteristics: true,
            DescriptionLengthByLanguage: new Dictionary<string, int> { ["fr"] = 320, ["en"] = 320 });
    }

    private static Mock<IImageRepository> CreateEmptyImageRepository()
    {
        return CreateImageRepository();
    }

    private static Mock<IImageRepository> CreateImageRepository(params Image[] images)
    {
        Mock<IImageRepository> imageRepository = new Mock<IImageRepository>(MockBehavior.Strict);
        imageRepository
            .Setup(repository => repository.GetPageAsync(
                1,
                1,
                It.IsAny<ImageSearchCriteria>(),
                It.IsAny<CancellationToken>()))
            .Returns((int page, int pageSize, ImageSearchCriteria criteria, CancellationToken cancellationToken) =>
            {
                List<Image> matchingImages = images
                    .Where(image => MatchesCriteria(image, criteria))
                    .ToList();
                IReadOnlyCollection<Image> pageItems = matchingImages
                    .Take(1)
                    .ToList();

                return Task.FromResult(new PagedResult<Image>(pageItems, page, pageSize, matchingImages.Count));
            });

        return imageRepository;
    }

    private static Image CreateImage(string id, ImageOwnerType ownerType, string ownerId, ImageCategory category)
    {
        return new Image
        {
            Id = id,
            OwnerType = ownerType,
            OwnerId = ownerId,
            Category = category,
            IsPublished = true,
        };
    }

    private static bool MatchesCriteria(Image image, ImageSearchCriteria criteria)
    {
        if (criteria.Category.HasValue && image.Category != criteria.Category.Value)
        {
            return false;
        }

        if (criteria.OwnerType.HasValue && image.OwnerType != criteria.OwnerType.Value)
        {
            return false;
        }

        if (!string.IsNullOrWhiteSpace(criteria.OwnerId) && !string.Equals(image.OwnerId, criteria.OwnerId.Trim(), StringComparison.OrdinalIgnoreCase))
        {
            return false;
        }

        if (criteria.OwnerIds is not null && !criteria.OwnerIds.Contains(image.OwnerId, StringComparer.OrdinalIgnoreCase))
        {
            return false;
        }

        if (criteria.IsPublished.HasValue && image.IsPublished != criteria.IsPublished.Value)
        {
            return false;
        }

        if (criteria.HasOwner.HasValue)
        {
            bool hasOwner = image.OwnerType != ImageOwnerType.None && !string.IsNullOrWhiteSpace(image.OwnerId);
            if (hasOwner != criteria.HasOwner.Value)
            {
                return false;
            }
        }

        return true;
    }
}
