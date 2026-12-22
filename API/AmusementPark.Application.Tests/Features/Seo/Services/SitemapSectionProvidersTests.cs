using AmusementPark.Application.Common.Results;
using AmusementPark.Application.Common.Requests;
using AmusementPark.Application.Features.AttractionManufacturers.Ports;
using AmusementPark.Application.Features.History.Ports;
using AmusementPark.Application.Features.ParkFounders.Ports;
using AmusementPark.Application.Features.ParkItems;
using AmusementPark.Application.Features.Images.Contracts;
using AmusementPark.Application.Features.Images.Ports;
using AmusementPark.Application.Features.ParkItems.Ports;
using AmusementPark.Application.Features.Parks.Contracts;
using AmusementPark.Application.Features.ParkOperators.Ports;
using AmusementPark.Application.Features.Parks.Ports;
using AmusementPark.Application.Features.ParkWeather.Ports;
using AmusementPark.Application.Features.ParkWeather.Services;
using AmusementPark.Application.Features.ParkZones.Ports;
using AmusementPark.Application.Features.Seo.Models;
using AmusementPark.Application.Features.Seo.Services;
using AmusementPark.Application.Features.StandaloneAttractions.Ports;
using AmusementPark.Application.Features.Videos.Contracts;
using AmusementPark.Application.Features.Videos.Ports;
using AmusementPark.Core.Domain.History;
using AmusementPark.Core.Domain.Images;
using AmusementPark.Core.Domain.Parks;
using AmusementPark.Core.Domain.Videos;
using AmusementPark.Core.Domain.Weather;
using AmusementPark.Core.Localization;
using Moq;
using Xunit;

namespace AmusementPark.Application.Tests.Features.Seo.Services;

public sealed class SitemapSectionProvidersTests
{
    [Fact]
    public async Task StaticPagesProvider_WhenLanguagesAreBlank_ShouldFallbackToEnglishStaticPages()
    {
        StaticPagesSitemapSectionProvider provider = new StaticPagesSitemapSectionProvider();

        IReadOnlyCollection<SitemapUrlEntry> urls = await provider.GetUrlsAsync(new SitemapGenerationContext(), CancellationToken.None);

        Assert.Equal(9, urls.Count);
        Assert.Contains(urls, static url => url.RelativePath == "/en/home" && url.Priority == 1.0m);
        Assert.DoesNotContain(urls, static url => url.RelativePath == "/en/sitemap");
        Assert.Contains(urls, static url => url.RelativePath == "/en/rankings" && url.Priority == 0.82m);
        Assert.Contains(urls, static url => url.RelativePath == "/en/rankings/methodology" && url.ChangeFrequency == "monthly");
        Assert.Contains(urls, static url => url.RelativePath == "/en/manufacturers" && url.ChangeFrequency == "weekly");
        Assert.Contains(urls, static url => url.RelativePath == "/en/privacy" && url.ChangeFrequency == "yearly");
        Assert.Contains(urls, static url => url.RelativePath == "/en/contact" && url.ChangeFrequency == "monthly");
        Assert.Contains(urls, static url => url.RelativePath == "/en/versions" && url.ChangeFrequency == "monthly");
        Assert.DoesNotContain(urls, static url => url.RelativePath.Contains("/rankings/shared/", StringComparison.OrdinalIgnoreCase));
    }

    [Fact]
    public async Task StaticPagesProvider_WhenLanguagesContainDuplicatesAndWhitespace_ShouldNormalizeLanguages()
    {
        StaticPagesSitemapSectionProvider provider = new StaticPagesSitemapSectionProvider();
        SitemapGenerationContext context = new SitemapGenerationContext
        {
            SupportedLanguages = new[] { " FR ", "fr", "EN", " " },
        };

        IReadOnlyCollection<SitemapUrlEntry> urls = await provider.GetUrlsAsync(context, CancellationToken.None);

        Assert.Equal(18, urls.Count);
        Assert.Contains(urls, static url => url.RelativePath == "/fr/home");
        Assert.DoesNotContain(urls, static url => url.RelativePath.EndsWith("/sitemap", StringComparison.OrdinalIgnoreCase));
        Assert.Contains(urls, static url => url.RelativePath == "/en/home");
        Assert.Contains(urls, static url => url.RelativePath == "/fr/rankings");
        Assert.Contains(urls, static url => url.RelativePath == "/fr/rankings/methodology");
        Assert.Contains(urls, static url => url.RelativePath == "/fr/manufacturers");
        Assert.Contains(urls, static url => url.RelativePath == "/fr/contact");
        Assert.Contains(urls, static url => url.RelativePath == "/en/versions");
    }

    [Fact]
    public void ParksProviderIsPublicPark_WhenParkIsVisibleAndRelevant_ShouldReturnTrue()
    {
        Park park = new Park
        {
            Id = "park-1",
            Name = "Park",
            IsVisible = true,
            AdminReviewStatus = AdminReviewStatus.Validated,
        };

        bool result = ParksSitemapSectionProvider.IsPublicPark(park);

        Assert.True(result);
    }

    [Theory]
    [InlineData(ParkStatus.Planned)]
    [InlineData(ParkStatus.UnderConstruction)]
    [InlineData(ParkStatus.TemporarilyClosed)]
    [InlineData(ParkStatus.Cancelled)]
    public void ParksProviderIsPublicPark_WhenDocumentedLifecycleStatusIsPublished_ShouldReturnTrue(ParkStatus status)
    {
        Park park = new Park
        {
            Id = "park-1",
            Name = "Documented project",
            IsVisible = true,
            Status = status,
            AdminReviewStatus = AdminReviewStatus.Validated,
        };

        Assert.True(ParksSitemapSectionProvider.IsPublicPark(park));
    }

    [Fact]
    public void ParksProviderIsPublicPark_WhenParkIsClosedDefinitively_ShouldReturnTrue()
    {
        Park park = new Park
        {
            Id = "park-1",
            Name = "Historical park",
            IsVisible = true,
            Status = ParkStatus.ClosedDefinitively,
            AdminReviewStatus = AdminReviewStatus.Validated,
        };

        Assert.True(ParksSitemapSectionProvider.IsPublicPark(park));
    }

    [Theory]
    [InlineData(ParkStatus.Planned)]
    [InlineData(ParkStatus.UnderConstruction)]
    [InlineData(ParkStatus.TemporarilyClosed)]
    [InlineData(ParkStatus.ClosedDefinitively)]
    [InlineData(ParkStatus.Cancelled)]
    public void ParksProviderHasWeatherCoordinates_WhenParkIsNotOperating_ShouldReturnFalse(ParkStatus status)
    {
        Park park = CreateLocatedPark("park-1", "Lifecycle park", DateTime.UtcNow);
        park.Status = status;

        Assert.False(ParksSitemapSectionProvider.HasWeatherCoordinates(park));
    }

    [Theory]
    [InlineData("", "Park", true, AdminReviewStatus.Validated)]
    [InlineData("park-1", "", true, AdminReviewStatus.Validated)]
    [InlineData("park-1", "Park", false, AdminReviewStatus.Validated)]
    [InlineData("park-1", "Park", true, AdminReviewStatus.NotRelevant)]
    public void ParksProviderIsPublicPark_WhenParkIsNotIndexable_ShouldReturnFalse(string id, string name, bool isVisible, AdminReviewStatus status)
    {
        Park park = new Park
        {
            Id = id,
            Name = name,
            IsVisible = isVisible,
            AdminReviewStatus = status,
        };

        bool result = ParksSitemapSectionProvider.IsPublicPark(park);

        Assert.False(result);
    }

    [Fact]
    public async Task ParksProvider_WhenRepositoryReturnsMixedParks_ShouldReturnUrlsOnlyForPublicParks()
    {
        CancellationToken cancellationToken = new CancellationTokenSource().Token;
        Park[] parks = new[]
        {
            CreateLocatedPark("park-1", "Parc Astérix", new DateTime(2026, 1, 1, 0, 0, 0, DateTimeKind.Utc)),
            new Park { Id = "hidden", Name = "Hidden", IsVisible = false, AdminReviewStatus = AdminReviewStatus.Validated },
        };
        Mock<IParkRepository> repository = new Mock<IParkRepository>(MockBehavior.Strict);
        Mock<IParkItemRepository> itemRepository = new Mock<IParkItemRepository>(MockBehavior.Strict);
        SetupPublicSitemapParks(repository, parks);
        SetupPublicSitemapItems(itemRepository, Array.Empty<ParkItem>());
        ParksSitemapSectionProvider provider = new ParksSitemapSectionProvider(repository.Object, itemRepository.Object, CreateWeatherRepository(7).Object, new ParkWeatherLocalDateResolver(), CreateImageRepository().Object);
        SitemapGenerationContext context = new SitemapGenerationContext { SupportedLanguages = new[] { "fr" } };

        IReadOnlyCollection<SitemapUrlEntry> urls = await provider.GetUrlsAsync(context, cancellationToken);

        Assert.Equal(2, urls.Count);
        Assert.Contains(urls, static url => url.RelativePath == "/fr/park/park-1/parc-asterix");
        Assert.Contains(urls, static url => url.RelativePath == "/fr/park/park-1/parc-asterix/weather" && url.ChangeFrequency == "daily" && url.Priority == 0.76m);
        Assert.DoesNotContain(urls, static url => url.RelativePath == "/fr/park/park-1/parc-asterix/items");
        Assert.DoesNotContain(urls, static url => url.RelativePath.EndsWith("/images", StringComparison.OrdinalIgnoreCase));
        Assert.DoesNotContain(urls, static url => url.RelativePath.Contains("hidden", StringComparison.OrdinalIgnoreCase));
        repository.VerifyAll();
        itemRepository.VerifyAll();
    }

    [Fact]
    public async Task ParksProvider_WhenPublicParkHasNoUsableCoordinates_ShouldNotReturnWeatherUrl()
    {
        Park parkWithoutCoordinates = new Park
        {
            Id = "park-1",
            Name = "No Coordinates Park",
            IsVisible = true,
            AdminReviewStatus = AdminReviewStatus.Validated,
        };
        Park parkWithZeroCoordinates = new Park
        {
            Id = "park-2",
            Name = "Zero Coordinates Park",
            IsVisible = true,
            AdminReviewStatus = AdminReviewStatus.Validated,
        };
        parkWithZeroCoordinates.SetPosition(0d, 0d);
        Mock<IParkRepository> repository = new Mock<IParkRepository>(MockBehavior.Strict);
        Mock<IParkItemRepository> itemRepository = new Mock<IParkItemRepository>(MockBehavior.Strict);
        SetupPublicSitemapParks(repository, new[] { parkWithoutCoordinates, parkWithZeroCoordinates });
        SetupPublicSitemapItems(itemRepository, Array.Empty<ParkItem>());
        ParksSitemapSectionProvider provider = new ParksSitemapSectionProvider(repository.Object, itemRepository.Object, CreateWeatherRepository(0).Object, new ParkWeatherLocalDateResolver(), CreateImageRepository().Object);
        SitemapGenerationContext context = new SitemapGenerationContext { SupportedLanguages = new[] { "fr" } };

        IReadOnlyCollection<SitemapUrlEntry> urls = await provider.GetUrlsAsync(context, CancellationToken.None);

        Assert.Contains(urls, static url => url.RelativePath == "/fr/park/park-1/no-coordinates-park");
        Assert.Contains(urls, static url => url.RelativePath == "/fr/park/park-2/zero-coordinates-park");
        Assert.DoesNotContain(urls, static url => url.RelativePath.EndsWith("/weather", StringComparison.OrdinalIgnoreCase));
        repository.VerifyAll();
        itemRepository.VerifyAll();
    }

    [Fact]
    public async Task ParksProvider_WhenPublicParkHasInteractiveOrOfficialMap_ShouldNotReturnMapUrl()
    {
        Park parkWithMapMarker = new Park
        {
            Id = "park-1",
            Name = "Visible Park",
            IsVisible = true,
            AdminReviewStatus = AdminReviewStatus.Validated,
            UpdatedAtUtc = new DateTime(2026, 1, 2, 0, 0, 0, DateTimeKind.Utc),
        };
        Park parkWithoutMapMarker = new Park
        {
            Id = "park-2",
            Name = "No Map Park",
            IsVisible = true,
            AdminReviewStatus = AdminReviewStatus.Validated,
        };
        parkWithoutMapMarker.SetPosition(48.86, 2.35);
        Park parkWithOfficialMap = new Park
        {
            Id = "park-3",
            Name = "Official Map Park",
            IsVisible = true,
            AdminReviewStatus = AdminReviewStatus.Validated,
            OfficialMaps = new List<ParkOfficialMap>
            {
                new ParkOfficialMap
                {
                    Id = "map-2026",
                    Year = 2026,
                    Format = ParkOfficialMapFormat.Pdf,
                    DocumentUrl = "https://park.example/map.pdf",
                    IsVisible = true,
                },
            },
        };
        ParkItem locatedItem = new ParkItem
        {
            Id = "item-1",
            ParkId = "park-1",
            Name = "Located attraction",
            IsVisible = true,
            AdminReviewStatus = AdminReviewStatus.Validated,
        };
        locatedItem.SetPosition(48.87, 2.36);
        ParkItem secondLocatedItem = new ParkItem
        {
            Id = "item-2",
            ParkId = "park-1",
            Name = "Second located attraction",
            IsVisible = true,
            AdminReviewStatus = AdminReviewStatus.Validated,
        };
        secondLocatedItem.SetPosition(48.88, 2.37);
        Mock<IParkRepository> repository = new Mock<IParkRepository>(MockBehavior.Strict);
        Mock<IParkItemRepository> itemRepository = new Mock<IParkItemRepository>(MockBehavior.Strict);
        SetupPublicSitemapParks(repository, new[] { parkWithMapMarker, parkWithoutMapMarker, parkWithOfficialMap });
        SetupPublicSitemapItems(itemRepository, new[] { locatedItem, secondLocatedItem });
        ParksSitemapSectionProvider provider = new ParksSitemapSectionProvider(repository.Object, itemRepository.Object, CreateWeatherRepository(0).Object, new ParkWeatherLocalDateResolver(), CreateImageRepository().Object);
        SitemapGenerationContext context = new SitemapGenerationContext { SupportedLanguages = new[] { "fr" } };

        IReadOnlyCollection<SitemapUrlEntry> urls = await provider.GetUrlsAsync(context, CancellationToken.None);

        Assert.Contains(urls, static url => url.RelativePath == "/fr/park/park-1/visible-park");
        Assert.DoesNotContain(urls, static url => url.RelativePath.EndsWith("/map", StringComparison.OrdinalIgnoreCase));
        repository.VerifyAll();
        itemRepository.VerifyAll();
    }

    [Fact]
    public async Task ParksProvider_WhenLocatedParkHasNoForecastAvailable_ShouldNotReturnWeatherUrl()
    {
        Park[] parks = new[]
        {
            CreateLocatedPark("park-1", "Parc Astérix", new DateTime(2026, 1, 1, 0, 0, 0, DateTimeKind.Utc)),
        };
        Mock<IParkRepository> repository = new Mock<IParkRepository>(MockBehavior.Strict);
        Mock<IParkItemRepository> itemRepository = new Mock<IParkItemRepository>(MockBehavior.Strict);
        SetupPublicSitemapParks(repository, parks);
        SetupPublicSitemapItems(itemRepository, Array.Empty<ParkItem>());
        ParksSitemapSectionProvider provider = new ParksSitemapSectionProvider(repository.Object, itemRepository.Object, CreateWeatherRepository(0).Object, new ParkWeatherLocalDateResolver(), CreateImageRepository().Object);
        SitemapGenerationContext context = new SitemapGenerationContext { SupportedLanguages = new[] { "fr" } };

        IReadOnlyCollection<SitemapUrlEntry> urls = await provider.GetUrlsAsync(context, CancellationToken.None);

        Assert.Single(urls);
        Assert.Contains(urls, static url => url.RelativePath == "/fr/park/park-1/parc-asterix");
        Assert.DoesNotContain(urls, static url => url.RelativePath.EndsWith("/weather", StringComparison.OrdinalIgnoreCase));
        repository.VerifyAll();
        itemRepository.VerifyAll();
    }

    [Fact]
    public async Task ParkImagesProvider_WhenPublicParkHasPublishedImages_ShouldReturnNoUrl()
    {
        CancellationToken cancellationToken = new CancellationTokenSource().Token;
        Park[] parks = new[]
        {
            new Park { Id = "park-1", Name = "Parc Asterix", IsVisible = true, AdminReviewStatus = AdminReviewStatus.Validated, UpdatedAtUtc = new DateTime(2026, 1, 1, 0, 0, 0, DateTimeKind.Utc) },
            new Park { Id = "park-2", Name = "No Photos", IsVisible = true, AdminReviewStatus = AdminReviewStatus.Validated },
            new Park { Id = "hidden", Name = "Hidden", IsVisible = false, AdminReviewStatus = AdminReviewStatus.Validated },
        };
        Mock<IParkRepository> parkRepository = new Mock<IParkRepository>(MockBehavior.Strict);
        Mock<IParkItemRepository> itemRepository = new Mock<IParkItemRepository>(MockBehavior.Strict);
        Mock<IImageRepository> imageRepository = CreateImageRepository(
            CreateImage("image-park-1", ImageOwnerType.Park, "park-1", ImageCategory.Park),
            CreateImage("image-park-2", ImageOwnerType.Park, "park-1", ImageCategory.Park),
            CreateImage("image-park-3", ImageOwnerType.Park, "park-1", ImageCategory.Park));
        SetupPublicSitemapParks(parkRepository, parks);
        SetupPublicSitemapItems(itemRepository, Array.Empty<ParkItem>());
        ParkImagesSitemapSectionProvider provider = new ParkImagesSitemapSectionProvider(parkRepository.Object, itemRepository.Object, imageRepository.Object);
        SitemapGenerationContext context = new SitemapGenerationContext { SupportedLanguages = new[] { "fr", "en" } };

        IReadOnlyCollection<SitemapUrlEntry> urls = await provider.GetUrlsAsync(context, cancellationToken);

        Assert.Empty(urls);
        parkRepository.VerifyAll();
        itemRepository.VerifyAll();
        imageRepository.VerifyAll();
    }

    [Fact]
    public async Task ParkImagesProvider_WhenPublicParkItemHasPublishedImages_ShouldReturnNoUrl()
    {
        CancellationToken cancellationToken = new CancellationTokenSource().Token;
        Park[] parks = new[]
        {
            new Park { Id = "park-1", Name = "Visible Park", IsVisible = true, AdminReviewStatus = AdminReviewStatus.Validated, UpdatedAtUtc = new DateTime(2026, 1, 1, 0, 0, 0, DateTimeKind.Utc) },
        };
        ParkItem[] itemCandidates = new[]
        {
            new ParkItem { Id = "item-1", ParkId = "park-1", Name = "Attraction familiale", IsVisible = true, AdminReviewStatus = AdminReviewStatus.Validated, UpdatedAtUtc = new DateTime(2026, 2, 3, 0, 0, 0, DateTimeKind.Utc) },
        };
        Mock<IParkRepository> parkRepository = new Mock<IParkRepository>(MockBehavior.Strict);
        Mock<IParkItemRepository> itemRepository = new Mock<IParkItemRepository>(MockBehavior.Strict);
        Mock<IImageRepository> imageRepository = CreateImageRepository(
            CreateImage("image-item-1", ImageOwnerType.ParkItem, "item-1", ImageCategory.ParkItem),
            CreateImage("image-item-2", ImageOwnerType.ParkItem, "item-1", ImageCategory.ParkItem),
            CreateImage("image-item-3", ImageOwnerType.ParkItem, "item-1", ImageCategory.ParkItem));
        SetupPublicSitemapParks(parkRepository, parks);
        SetupPublicSitemapItems(itemRepository, itemCandidates);
        ParkImagesSitemapSectionProvider provider = new ParkImagesSitemapSectionProvider(parkRepository.Object, itemRepository.Object, imageRepository.Object);
        SitemapGenerationContext context = new SitemapGenerationContext { SupportedLanguages = new[] { "fr" } };

        IReadOnlyCollection<SitemapUrlEntry> urls = await provider.GetUrlsAsync(context, cancellationToken);

        Assert.Empty(urls);
        parkRepository.VerifyAll();
        itemRepository.VerifyAll();
        imageRepository.VerifyAll();
    }

    [Fact]
    public async Task ParkItemListsProvider_WhenPublicItemsExist_ShouldReturnNoUrl()
    {
        ParkItem[] itemCandidates = new[]
        {
            new ParkItem { Id = "item-1", ParkId = "park-1", Name = "Attraction familiale", IsVisible = true, AdminReviewStatus = AdminReviewStatus.Validated, UpdatedAtUtc = new DateTime(2026, 2, 3, 0, 0, 0, DateTimeKind.Utc) },
            new ParkItem { Id = "item-2", ParkId = "park-1", Name = "Restaurant", IsVisible = true, AdminReviewStatus = AdminReviewStatus.Validated, UpdatedAtUtc = new DateTime(2026, 2, 4, 0, 0, 0, DateTimeKind.Utc) },
        };
        Mock<IParkRepository> parkRepository = new Mock<IParkRepository>(MockBehavior.Strict);
        Mock<IParkItemRepository> itemRepository = new Mock<IParkItemRepository>(MockBehavior.Strict);
        SetupPublicSitemapItems(itemRepository, itemCandidates);
        parkRepository.Setup(item => item.GetByIdsAsync(It.Is<IEnumerable<string>>(ids => !ids.Any()), It.IsAny<CancellationToken>()))
            .ReturnsAsync(Array.Empty<Park>());
        ParkItemListsSitemapSectionProvider provider = new ParkItemListsSitemapSectionProvider(parkRepository.Object, itemRepository.Object);
        SitemapGenerationContext context = new SitemapGenerationContext { SupportedLanguages = new[] { "fr", "en" } };

        IReadOnlyCollection<SitemapUrlEntry> urls = await provider.GetUrlsAsync(context, CancellationToken.None);

        Assert.Empty(urls);
        parkRepository.VerifyAll();
        itemRepository.VerifyAll();
    }

    [Fact]
    public async Task ParkZonesProvider_WhenVisibleZoneHasPublicItems_ShouldReturnZoneOverviewAndDetailUrls()
    {
        ParkItem[] itemCandidates = new[]
        {
            new ParkItem { Id = "item-1", ParkId = "park-1", ZoneId = "zone-1", Name = "Attraction familiale", IsVisible = true, AdminReviewStatus = AdminReviewStatus.Validated, UpdatedAtUtc = new DateTime(2026, 2, 3, 0, 0, 0, DateTimeKind.Utc) },
            new ParkItem { Id = "item-2", ParkId = "park-1", ZoneId = "zone-hidden", Name = "Hidden zone item", IsVisible = true, AdminReviewStatus = AdminReviewStatus.Validated },
            new ParkItem { Id = "item-3", ParkId = "park-1", Name = "No zone item", IsVisible = true, AdminReviewStatus = AdminReviewStatus.Validated },
            new ParkItem { Id = "item-4", ParkId = "park-1", ZoneId = "zone-2", Name = "Second zone attraction", IsVisible = true, AdminReviewStatus = AdminReviewStatus.Validated, UpdatedAtUtc = new DateTime(2026, 2, 4, 0, 0, 0, DateTimeKind.Utc) },
            new ParkItem { Id = "item-5", ParkId = "park-1", ZoneId = "zone-1", UpdatedAtUtc = new DateTime(2026, 2, 1, 0, 0, 0, DateTimeKind.Utc), Name = "Manège enfants", IsVisible = true, AdminReviewStatus = AdminReviewStatus.Validated },
            new ParkItem { Id = "item-6", ParkId = "park-1", ZoneId = "zone-1", UpdatedAtUtc = new DateTime(2026, 2, 1, 0, 0, 0, DateTimeKind.Utc), Name = "Petit train", IsVisible = true, AdminReviewStatus = AdminReviewStatus.Validated },
            new ParkItem { Id = "item-7", ParkId = "park-1", ZoneId = "zone-1", UpdatedAtUtc = new DateTime(2026, 2, 1, 0, 0, 0, DateTimeKind.Utc), Name = "Carrousel", IsVisible = true, AdminReviewStatus = AdminReviewStatus.Validated },
            new ParkItem { Id = "item-8", ParkId = "park-1", ZoneId = "zone-1", UpdatedAtUtc = new DateTime(2026, 2, 1, 0, 0, 0, DateTimeKind.Utc), Name = "Bateaux tamponneurs", IsVisible = true, AdminReviewStatus = AdminReviewStatus.Validated },
            new ParkItem { Id = "item-9", ParkId = "park-1", ZoneId = "zone-2", UpdatedAtUtc = new DateTime(2026, 2, 2, 0, 0, 0, DateTimeKind.Utc), Name = "Grande roue", IsVisible = true, AdminReviewStatus = AdminReviewStatus.Validated },
            new ParkItem { Id = "item-10", ParkId = "park-1", ZoneId = "zone-2", UpdatedAtUtc = new DateTime(2026, 2, 2, 0, 0, 0, DateTimeKind.Utc), Name = "Montagnes russes", IsVisible = true, AdminReviewStatus = AdminReviewStatus.Validated },
            new ParkItem { Id = "item-11", ParkId = "park-1", ZoneId = "zone-2", UpdatedAtUtc = new DateTime(2026, 2, 2, 0, 0, 0, DateTimeKind.Utc), Name = "Rivière rapide", IsVisible = true, AdminReviewStatus = AdminReviewStatus.Validated },
            new ParkItem { Id = "item-12", ParkId = "park-1", ZoneId = "zone-2", UpdatedAtUtc = new DateTime(2026, 2, 2, 0, 0, 0, DateTimeKind.Utc), Name = "Tour de chute", IsVisible = true, AdminReviewStatus = AdminReviewStatus.Validated },
        };
        ParkZone[] zones = new[]
        {
            new ParkZone { Id = "zone-1", ParkId = "park-1", Name = "Zone enfants", IsVisible = true, SortOrder = 1, UpdatedAtUtc = new DateTime(2026, 2, 2, 0, 0, 0, DateTimeKind.Utc), Descriptions = new List<LocalizedText> { new LocalizedText("fr", new string('a', 320)) } },
            new ParkZone { Id = "zone-hidden", ParkId = "park-1", Name = "Zone cachee", IsVisible = false, SortOrder = 2 },
            new ParkZone { Id = "zone-empty", ParkId = "park-1", Name = "Zone vide", IsVisible = true, SortOrder = 3 },
            new ParkZone { Id = "zone-2", ParkId = "park-1", Name = "Deuxieme zone", IsVisible = true, SortOrder = 4, Descriptions = new List<LocalizedText> { new LocalizedText("fr", new string('b', 320)) } },
        };
        Mock<IParkRepository> parkRepository = new Mock<IParkRepository>(MockBehavior.Strict);
        Mock<IParkZoneRepository> zoneRepository = new Mock<IParkZoneRepository>(MockBehavior.Strict);
        Mock<IParkItemRepository> itemRepository = new Mock<IParkItemRepository>(MockBehavior.Strict);
        SetupPublicSitemapItems(itemRepository, itemCandidates);
        parkRepository.Setup(item => item.GetByIdsAsync(It.Is<IEnumerable<string>>(ids => ids.SequenceEqual(new[] { "park-1" })), It.IsAny<CancellationToken>()))
            .ReturnsAsync(new[] { new Park { Id = "park-1", Name = "Visible Park", IsVisible = true, AdminReviewStatus = AdminReviewStatus.Validated } });
        zoneRepository.Setup(item => item.GetByParkIdAsync("park-1", It.IsAny<CancellationToken>())).ReturnsAsync(zones);
        ParkZonesSitemapSectionProvider provider = new ParkZonesSitemapSectionProvider(parkRepository.Object, zoneRepository.Object, itemRepository.Object);
        SitemapGenerationContext context = new SitemapGenerationContext { SupportedLanguages = new[] { "fr" } };

        IReadOnlyCollection<SitemapUrlEntry> urls = await provider.GetUrlsAsync(context, CancellationToken.None);

        Assert.Equal(3, urls.Count);
        Assert.Contains(urls, static url => url.RelativePath == "/fr/park/park-1/visible-park/zones");
        Assert.Contains(urls, static url => url.RelativePath == "/fr/park/park-1/visible-park/zone/zone-1/zone-enfants" && url.LastModifiedUtc == new DateTime(2026, 2, 3, 0, 0, 0, DateTimeKind.Utc));
        Assert.Contains(urls, static url => url.RelativePath == "/fr/park/park-1/visible-park/zone/zone-2/deuxieme-zone");
        Assert.DoesNotContain(urls, static url => url.RelativePath.Contains("zone-hidden", StringComparison.OrdinalIgnoreCase));
        Assert.DoesNotContain(urls, static url => url.RelativePath.Contains("zone-empty", StringComparison.OrdinalIgnoreCase));
        parkRepository.VerifyAll();
        zoneRepository.VerifyAll();
        itemRepository.VerifyAll();
    }

    [Fact]
    public async Task ParkZonesProvider_WhenZoneDescriptionIsTooShort_ShouldSkipZoneAndOverviewUrls()
    {
        ParkItem[] itemCandidates = new[]
        {
            new ParkItem { Id = "item-1", ParkId = "park-1", ZoneId = "zone-1", Name = "Attraction familiale", IsVisible = true, AdminReviewStatus = AdminReviewStatus.Validated },
            new ParkItem { Id = "item-2", ParkId = "park-1", ZoneId = "zone-1", Name = "Manège enfants", IsVisible = true, AdminReviewStatus = AdminReviewStatus.Validated },
            new ParkItem { Id = "item-3", ParkId = "park-1", ZoneId = "zone-1", Name = "Petit train", IsVisible = true, AdminReviewStatus = AdminReviewStatus.Validated },
            new ParkItem { Id = "item-4", ParkId = "park-1", ZoneId = "zone-1", Name = "Carrousel", IsVisible = true, AdminReviewStatus = AdminReviewStatus.Validated },
            new ParkItem { Id = "item-5", ParkId = "park-1", ZoneId = "zone-1", UpdatedAtUtc = new DateTime(2026, 2, 1, 0, 0, 0, DateTimeKind.Utc), Name = "Bateaux tamponneurs", IsVisible = true, AdminReviewStatus = AdminReviewStatus.Validated },
            new ParkItem { Id = "item-6", ParkId = "park-1", ZoneId = "zone-2", Name = "Grande roue", IsVisible = true, AdminReviewStatus = AdminReviewStatus.Validated },
            new ParkItem { Id = "item-7", ParkId = "park-1", ZoneId = "zone-2", Name = "Montagnes russes", IsVisible = true, AdminReviewStatus = AdminReviewStatus.Validated },
            new ParkItem { Id = "item-8", ParkId = "park-1", ZoneId = "zone-2", Name = "Rivière rapide", IsVisible = true, AdminReviewStatus = AdminReviewStatus.Validated },
            new ParkItem { Id = "item-9", ParkId = "park-1", ZoneId = "zone-2", UpdatedAtUtc = new DateTime(2026, 2, 2, 0, 0, 0, DateTimeKind.Utc), Name = "Tour de chute", IsVisible = true, AdminReviewStatus = AdminReviewStatus.Validated },
            new ParkItem { Id = "item-10", ParkId = "park-1", ZoneId = "zone-2", UpdatedAtUtc = new DateTime(2026, 2, 2, 0, 0, 0, DateTimeKind.Utc), Name = "Toboggan aquatique", IsVisible = true, AdminReviewStatus = AdminReviewStatus.Validated },
        };
        ParkZone[] zones = new[]
        {
            new ParkZone { Id = "zone-1", ParkId = "park-1", Name = "Zone enfants", IsVisible = true, SortOrder = 1, Descriptions = new List<LocalizedText> { new LocalizedText("fr", new string('a', 320)) } },
            new ParkZone { Id = "zone-2", ParkId = "park-1", Name = "Zone aquatique", IsVisible = true, SortOrder = 2, Descriptions = new List<LocalizedText> { new LocalizedText("fr", new string('b', 120)) } },
        };
        Mock<IParkRepository> parkRepository = new Mock<IParkRepository>(MockBehavior.Strict);
        Mock<IParkZoneRepository> zoneRepository = new Mock<IParkZoneRepository>(MockBehavior.Strict);
        Mock<IParkItemRepository> itemRepository = new Mock<IParkItemRepository>(MockBehavior.Strict);
        SetupPublicSitemapItems(itemRepository, itemCandidates);
        parkRepository.Setup(item => item.GetByIdsAsync(It.Is<IEnumerable<string>>(ids => ids.SequenceEqual(new[] { "park-1" })), It.IsAny<CancellationToken>()))
            .ReturnsAsync(new[] { new Park { Id = "park-1", Name = "Visible Park", IsVisible = true, AdminReviewStatus = AdminReviewStatus.Validated } });
        zoneRepository.Setup(item => item.GetByParkIdAsync("park-1", It.IsAny<CancellationToken>())).ReturnsAsync(zones);
        ParkZonesSitemapSectionProvider provider = new ParkZonesSitemapSectionProvider(parkRepository.Object, zoneRepository.Object, itemRepository.Object);
        SitemapGenerationContext context = new SitemapGenerationContext { SupportedLanguages = new[] { "fr" } };

        IReadOnlyCollection<SitemapUrlEntry> urls = await provider.GetUrlsAsync(context, CancellationToken.None);

        // Une seule zone indexable : son URL détail est émise, mais la liste
        // exige au moins deux zones indexables et la zone courte est exclue.
        Assert.Single(urls);
        Assert.Contains(urls, static url => url.RelativePath == "/fr/park/park-1/visible-park/zone/zone-1/zone-enfants");
        Assert.DoesNotContain(urls, static url => url.RelativePath == "/fr/park/park-1/visible-park/zones");
        Assert.DoesNotContain(urls, static url => url.RelativePath.Contains("zone-2", StringComparison.OrdinalIgnoreCase));
        parkRepository.VerifyAll();
        zoneRepository.VerifyAll();
        itemRepository.VerifyAll();
    }

    [Fact]
    public async Task ParkItemsProvider_WhenVisibleItemHasVisibleParentPark_ShouldReturnUrlForEachLanguage()
    {
        ParkItem indexableItem = CreateIndexableParkItem("item-1", "park-1", "Attraction familiale");
        indexableItem.UpdatedAtUtc = new DateTime(2026, 2, 3, 0, 0, 0, DateTimeKind.Utc);
        ParkItem[] itemCandidates = new[] { indexableItem };
        Mock<IParkRepository> parkRepository = new Mock<IParkRepository>(MockBehavior.Strict);
        Mock<IParkItemRepository> itemRepository = new Mock<IParkItemRepository>(MockBehavior.Strict);
        Mock<IImageRepository> imageRepository = CreateImageRepository();
        SetupPublicSitemapItems(itemRepository, itemCandidates);
        parkRepository.Setup(item => item.GetByIdsAsync(It.Is<IEnumerable<string>>(ids => ids.SequenceEqual(new[] { "park-1" })), It.IsAny<CancellationToken>()))
            .ReturnsAsync(new[] { new Park { Id = "park-1", Name = "Visible Park", IsVisible = true, AdminReviewStatus = AdminReviewStatus.Validated } });
        ParkItemsSitemapSectionProvider provider = new ParkItemsSitemapSectionProvider(parkRepository.Object, itemRepository.Object, imageRepository.Object);
        SitemapGenerationContext context = new SitemapGenerationContext { SupportedLanguages = new[] { "fr", "en" } };

        IReadOnlyCollection<SitemapUrlEntry> urls = await provider.GetUrlsAsync(context, CancellationToken.None);

        Assert.Equal(2, urls.Count);
        Assert.Contains(urls, static url => url.RelativePath == "/fr/park/park-1/visible-park/item/item-1/attraction-familiale" && url.LastModifiedUtc == new DateTime(2026, 2, 3, 0, 0, 0, DateTimeKind.Utc));
        Assert.Contains(urls, static url => url.RelativePath == "/en/park/park-1/visible-park/item/item-1/attraction-familiale");
        Assert.DoesNotContain(urls, static url => url.RelativePath.EndsWith("/images", StringComparison.OrdinalIgnoreCase));
        parkRepository.VerifyAll();
        itemRepository.VerifyAll();
        imageRepository.VerifyAll();
    }

    [Fact]
    public async Task ParksProvider_WhenPublicParkHasPublishedImages_ShouldAttachImageExtensionOnlyToParkSheet()
    {
        Park[] parks = new[]
        {
            CreateLocatedPark("park-1", "Parc Astérix", new DateTime(2026, 1, 1, 0, 0, 0, DateTimeKind.Utc)),
        };
        Image parkPhoto = CreateImage("image-park-1", ImageOwnerType.Park, "park-1", ImageCategory.Park);
        parkPhoto.Captions = new List<LocalizedText> { new LocalizedText("fr", "Entrée du parc") };
        Image parkLogo = CreateImage("image-logo-1", ImageOwnerType.Park, "park-1", ImageCategory.Logo);
        Image unpublishedPhoto = CreateImage("image-park-draft", ImageOwnerType.Park, "park-1", ImageCategory.Park);
        unpublishedPhoto.IsPublished = false;
        Image otherParkPhoto = CreateImage("image-park-other", ImageOwnerType.Park, "park-2", ImageCategory.Park);
        Mock<IParkRepository> repository = new Mock<IParkRepository>(MockBehavior.Strict);
        Mock<IParkItemRepository> itemRepository = new Mock<IParkItemRepository>(MockBehavior.Strict);
        Mock<IImageRepository> imageRepository = CreateImageRepository(parkPhoto, parkLogo, unpublishedPhoto, otherParkPhoto);
        SetupPublicSitemapParks(repository, parks);
        SetupPublicSitemapItems(itemRepository, Array.Empty<ParkItem>());
        ParksSitemapSectionProvider provider = new ParksSitemapSectionProvider(repository.Object, itemRepository.Object, CreateWeatherRepository(7).Object, new ParkWeatherLocalDateResolver(), imageRepository.Object);
        SitemapGenerationContext context = new SitemapGenerationContext { SupportedLanguages = new[] { "fr" } };

        IReadOnlyCollection<SitemapUrlEntry> urls = await provider.GetUrlsAsync(context, CancellationToken.None);

        SitemapUrlEntry parkSheet = Assert.Single(urls, static url => url.RelativePath == "/fr/park/park-1/parc-asterix");
        Assert.Equal(2, parkSheet.Images.Count);
        Assert.Contains(parkSheet.Images, static image => image.RelativePath == "/api/images/binary/image-park-1" && image.Caption == "Entrée du parc");
        Assert.Contains(parkSheet.Images, static image => image.RelativePath == "/api/images/binary/image-logo-1");
        SitemapUrlEntry weather = Assert.Single(urls, static url => url.RelativePath.EndsWith("/weather", StringComparison.Ordinal));
        Assert.Empty(weather.Images);
        repository.VerifyAll();
        itemRepository.VerifyAll();
        imageRepository.VerifyAll();
    }

    [Fact]
    public async Task ParkItemsProvider_WhenItemIsIndexable_ShouldAttachItsPublishedImagesToTheSheetOnly()
    {
        ParkItem indexableItem = CreateIndexableParkItem("item-1", "park-1", "Attraction familiale");
        ParkItem restaurantItem = CreateIndexableParkItem("item-2", "park-1", "Restaurant du parc", ParkItemCategory.Restaurant);
        ParkItem[] itemCandidates = new[] { indexableItem, restaurantItem };
        Image itemPhoto = CreateImage("image-item-1", ImageOwnerType.ParkItem, "item-1", ImageCategory.ParkItem);
        itemPhoto.AltTexts = new List<LocalizedText> { new LocalizedText("fr", "Le train du grand huit"), new LocalizedText("en", "The coaster train") };
        Image restaurantPhoto = CreateImage("image-item-2", ImageOwnerType.ParkItem, "item-2", ImageCategory.ParkItem);
        Mock<IParkRepository> parkRepository = new Mock<IParkRepository>(MockBehavior.Strict);
        Mock<IParkItemRepository> itemRepository = new Mock<IParkItemRepository>(MockBehavior.Strict);
        Mock<IImageRepository> imageRepository = CreateImageRepository(itemPhoto, restaurantPhoto);
        SetupPublicSitemapItems(itemRepository, itemCandidates);
        parkRepository.Setup(item => item.GetByIdsAsync(It.Is<IEnumerable<string>>(ids => ids.SequenceEqual(new[] { "park-1" })), It.IsAny<CancellationToken>()))
            .ReturnsAsync(new[] { new Park { Id = "park-1", Name = "Visible Park", IsVisible = true, AdminReviewStatus = AdminReviewStatus.Validated } });
        ParkItemsSitemapSectionProvider provider = new ParkItemsSitemapSectionProvider(parkRepository.Object, itemRepository.Object, imageRepository.Object);
        SitemapGenerationContext context = new SitemapGenerationContext { SupportedLanguages = new[] { "fr", "en" } };

        IReadOnlyCollection<SitemapUrlEntry> urls = await provider.GetUrlsAsync(context, CancellationToken.None);

        Assert.Equal(2, urls.Count);
        Assert.DoesNotContain(urls, static url => url.RelativePath.Contains("item-2", StringComparison.Ordinal));
        SitemapUrlEntry frenchSheet = Assert.Single(urls, static url => url.RelativePath.StartsWith("/fr/", StringComparison.Ordinal));
        SitemapImageEntry frenchImage = Assert.Single(frenchSheet.Images);
        Assert.Equal("/api/images/binary/image-item-1", frenchImage.RelativePath);
        Assert.Equal("Le train du grand huit", frenchImage.Caption);
        SitemapUrlEntry englishSheet = Assert.Single(urls, static url => url.RelativePath.StartsWith("/en/", StringComparison.Ordinal));
        SitemapImageEntry englishImage = Assert.Single(englishSheet.Images);
        Assert.Equal("The coaster train", englishImage.Caption);
        parkRepository.VerifyAll();
        itemRepository.VerifyAll();
        imageRepository.VerifyAll();
    }

    [Fact]
    public async Task ParkItemImagesProvider_WhenVisibleItemHasPublishedImages_ShouldReturnNoUrl()
    {
        ParkItem[] itemCandidates = new[]
        {
            new ParkItem { Id = "item-1", ParkId = "park-1", Name = "Attraction familiale", IsVisible = true, AdminReviewStatus = AdminReviewStatus.Validated, UpdatedAtUtc = new DateTime(2026, 2, 3, 0, 0, 0, DateTimeKind.Utc) },
            new ParkItem { Id = "item-2", ParkId = "park-1", Name = "No Photos", IsVisible = true, AdminReviewStatus = AdminReviewStatus.Validated },
        };
        Mock<IParkRepository> parkRepository = new Mock<IParkRepository>(MockBehavior.Strict);
        Mock<IParkItemRepository> itemRepository = new Mock<IParkItemRepository>(MockBehavior.Strict);
        Mock<IImageRepository> imageRepository = CreateImageRepository(
            CreateImage("image-item-1", ImageOwnerType.ParkItem, "item-1", ImageCategory.ParkItem),
            CreateImage("image-item-2", ImageOwnerType.ParkItem, "item-1", ImageCategory.ParkItem),
            CreateImage("image-item-3", ImageOwnerType.ParkItem, "item-1", ImageCategory.ParkItem));
        SetupPublicSitemapItems(itemRepository, itemCandidates);
        parkRepository.Setup(item => item.GetByIdsAsync(It.Is<IEnumerable<string>>(ids => ids.SequenceEqual(new[] { "park-1" })), It.IsAny<CancellationToken>()))
            .ReturnsAsync(new[] { new Park { Id = "park-1", Name = "Visible Park", IsVisible = true, AdminReviewStatus = AdminReviewStatus.Validated } });
        ParkItemImagesSitemapSectionProvider provider = new ParkItemImagesSitemapSectionProvider(parkRepository.Object, itemRepository.Object, imageRepository.Object);
        SitemapGenerationContext context = new SitemapGenerationContext { SupportedLanguages = new[] { "fr", "en" } };

        IReadOnlyCollection<SitemapUrlEntry> urls = await provider.GetUrlsAsync(context, CancellationToken.None);

        Assert.Empty(urls);
        parkRepository.VerifyAll();
        itemRepository.VerifyAll();
        imageRepository.VerifyAll();
    }

    [Fact]
    public async Task ParkVideosProvider_WhenPublicParkHasPublishedVideos_ShouldReturnListAndWatchUrls()
    {
        DateTime videoUpdatedAtUtc = new DateTime(2026, 3, 1, 0, 0, 0, DateTimeKind.Utc);
        Mock<IParkRepository> parkRepository = new Mock<IParkRepository>(MockBehavior.Strict);
        Mock<IParkItemRepository> itemRepository = new Mock<IParkItemRepository>(MockBehavior.Strict);
        Mock<IVideoRepository> videoRepository = CreateVideoRepository(
            CreateVideo("video-1", VideoOwnerType.Park, "park-1", "Front Row Ride", videoUpdatedAtUtc),
            CreateVideo("video-2", VideoOwnerType.ParkItem, "item-1", "Behind the Scenes", videoUpdatedAtUtc),
            CreateVideo("hidden-parent-video", VideoOwnerType.Park, "hidden-park", "Hidden Parent Video", new DateTime(2026, 3, 2, 0, 0, 0, DateTimeKind.Utc)),
            CreateVideo("draft-video", VideoOwnerType.Park, "park-1", "Draft Video", new DateTime(2026, 3, 3, 0, 0, 0, DateTimeKind.Utc), isPublished: false));
        itemRepository.Setup(repository => repository.GetByIdsAsync(
                It.Is<IReadOnlyCollection<string>>(ids => ids.SequenceEqual(new[] { "item-1" })),
                It.IsAny<CancellationToken>()))
            .ReturnsAsync(new[]
            {
                new ParkItem { Id = "item-1", ParkId = "park-1", Name = "Big Coaster", IsVisible = true, AdminReviewStatus = AdminReviewStatus.Validated },
            });
        parkRepository.Setup(repository => repository.GetByIdsAsync(
                It.Is<IEnumerable<string>>(ids => ids.Contains("park-1") && ids.Contains("hidden-park")),
                It.IsAny<CancellationToken>()))
            .ReturnsAsync(new[]
            {
                new Park { Id = "park-1", Name = "Visible Park", IsVisible = true, AdminReviewStatus = AdminReviewStatus.Validated, UpdatedAtUtc = new DateTime(2026, 2, 28, 0, 0, 0, DateTimeKind.Utc) },
                new Park { Id = "hidden-park", Name = "Hidden Park", IsVisible = false, AdminReviewStatus = AdminReviewStatus.Validated },
            });
        ParkVideosSitemapSectionProvider provider = new ParkVideosSitemapSectionProvider(parkRepository.Object, itemRepository.Object, videoRepository.Object);
        SitemapGenerationContext context = new SitemapGenerationContext { SupportedLanguages = new[] { "fr", "en" } };

        IReadOnlyCollection<SitemapUrlEntry> urls = await provider.GetUrlsAsync(context, CancellationToken.None);

        Assert.Equal(4, urls.Count);
        Assert.Contains(urls, url => url.RelativePath == "/fr/park/park-1/visible-park/videos" && url.LastModifiedUtc == videoUpdatedAtUtc && url.Priority == 0.72m);
        Assert.Contains(urls, url => url.RelativePath == "/fr/park/park-1/visible-park/videos/video-1/front-row-ride" && url.LastModifiedUtc == videoUpdatedAtUtc && url.Priority == 0.66m);
        Assert.Contains(urls, static url => url.RelativePath == "/en/park/park-1/visible-park/videos");
        Assert.Contains(urls, static url => url.RelativePath == "/en/park/park-1/visible-park/videos/video-1/front-row-ride");
        Assert.DoesNotContain(urls, static url => url.RelativePath.Contains("hidden", StringComparison.OrdinalIgnoreCase));
        Assert.DoesNotContain(urls, static url => url.RelativePath.Contains("draft", StringComparison.OrdinalIgnoreCase));
        parkRepository.VerifyAll();
        itemRepository.VerifyAll();
        videoRepository.VerifyAll();
    }

    [Fact]
    public async Task ParkVideosProvider_WhenVideoTargetsOneLanguage_ShouldReturnOnlyMatchingLanguageUrls()
    {
        DateTime videoUpdatedAtUtc = new DateTime(2026, 3, 1, 0, 0, 0, DateTimeKind.Utc);
        Mock<IParkRepository> parkRepository = new Mock<IParkRepository>(MockBehavior.Strict);
        Mock<IParkItemRepository> itemRepository = new Mock<IParkItemRepository>(MockBehavior.Strict);
        Mock<IVideoRepository> videoRepository = CreateVideoRepository(
            CreateVideo("video-1", VideoOwnerType.Park, "park-1", "Front Row Ride", videoUpdatedAtUtc, languageCodes: new[] { "fr" }));
        parkRepository.Setup(repository => repository.GetByIdsAsync(
                It.Is<IEnumerable<string>>(ids => ids.SequenceEqual(new[] { "park-1" })),
                It.IsAny<CancellationToken>()))
            .ReturnsAsync(new[]
            {
                new Park { Id = "park-1", Name = "Visible Park", IsVisible = true, AdminReviewStatus = AdminReviewStatus.Validated, UpdatedAtUtc = new DateTime(2026, 2, 28, 0, 0, 0, DateTimeKind.Utc) },
            });
        ParkVideosSitemapSectionProvider provider = new ParkVideosSitemapSectionProvider(parkRepository.Object, itemRepository.Object, videoRepository.Object);
        SitemapGenerationContext context = new SitemapGenerationContext { SupportedLanguages = new[] { "fr", "en" } };

        IReadOnlyCollection<SitemapUrlEntry> urls = await provider.GetUrlsAsync(context, CancellationToken.None);

        Assert.Single(urls);
        Assert.DoesNotContain(urls, static url => url.RelativePath.EndsWith("/videos", StringComparison.OrdinalIgnoreCase));
        Assert.Contains(urls, static url => url.RelativePath == "/fr/park/park-1/visible-park/videos/video-1/front-row-ride");
        Assert.DoesNotContain(urls, static url => url.RelativePath.StartsWith("/en/", StringComparison.OrdinalIgnoreCase));
        parkRepository.VerifyAll();
        itemRepository.VerifyAll();
        videoRepository.VerifyAll();
    }

    [Fact]
    public async Task ParkVideosProvider_WhenVideoHasFrenchDescription_ShouldAttachVideoExtensionOnlyToFrenchWatchUrl()
    {
        DateTime videoUpdatedAtUtc = new DateTime(2026, 3, 1, 0, 0, 0, DateTimeKind.Utc);
        Video video = CreateVideo("video-1", VideoOwnerType.Park, "park-1", "Front Row Ride", videoUpdatedAtUtc);
        video.ThumbnailImageId = "thumb-1";
        video.EmbedUrl = "https://www.youtube.com/embed/abcdefghijk";
        video.CanonicalUrl = "https://www.youtube.com/watch?v=abcdefghijk";
        video.Descriptions = new List<LocalizedText> { new LocalizedText("fr", "Vue embarquée complète du grand huit.") };
        Mock<IParkRepository> parkRepository = new Mock<IParkRepository>(MockBehavior.Strict);
        Mock<IParkItemRepository> itemRepository = new Mock<IParkItemRepository>(MockBehavior.Strict);
        Mock<IVideoRepository> videoRepository = CreateVideoRepository(video);
        parkRepository.Setup(repository => repository.GetByIdsAsync(
                It.Is<IEnumerable<string>>(ids => ids.SequenceEqual(new[] { "park-1" })),
                It.IsAny<CancellationToken>()))
            .ReturnsAsync(new[]
            {
                new Park { Id = "park-1", Name = "Visible Park", IsVisible = true, AdminReviewStatus = AdminReviewStatus.Validated, UpdatedAtUtc = new DateTime(2026, 2, 28, 0, 0, 0, DateTimeKind.Utc) },
            });
        ParkVideosSitemapSectionProvider provider = new ParkVideosSitemapSectionProvider(parkRepository.Object, itemRepository.Object, videoRepository.Object);
        SitemapGenerationContext context = new SitemapGenerationContext { SupportedLanguages = new[] { "fr", "en" } };

        IReadOnlyCollection<SitemapUrlEntry> urls = await provider.GetUrlsAsync(context, CancellationToken.None);

        SitemapUrlEntry frenchWatch = Assert.Single(urls, url => url.RelativePath == "/fr/park/park-1/visible-park/videos/video-1/front-row-ride");
        SitemapVideoEntry frenchVideo = Assert.Single(frenchWatch.Videos);
        Assert.Equal("Vue embarquée complète du grand huit.", frenchVideo.Description);
        Assert.Equal("/api/images/binary/thumb-1", frenchVideo.ThumbnailLocation);
        SitemapUrlEntry englishWatch = Assert.Single(urls, url => url.RelativePath == "/en/park/park-1/visible-park/videos/video-1/front-row-ride");
        Assert.Empty(englishWatch.Videos);
        Assert.All(urls.Where(url => url.RelativePath.EndsWith("/videos", StringComparison.Ordinal)), url => Assert.Empty(url.Videos));
        parkRepository.VerifyAll();
        itemRepository.VerifyAll();
        videoRepository.VerifyAll();
    }

    [Fact]
    public async Task ParkItemVideosProvider_WhenVideoHasDescription_ShouldAttachVideoExtensionToWatchUrl()
    {
        DateTime videoUpdatedAtUtc = new DateTime(2026, 4, 1, 0, 0, 0, DateTimeKind.Utc);
        Video video = CreateVideo("video-1", VideoOwnerType.ParkItem, "item-1", "Front Row Ride", videoUpdatedAtUtc);
        video.ThumbnailUrl = "https://i.ytimg.com/vi/abcdefghijk/hqdefault.jpg";
        video.EmbedUrl = "https://www.youtube.com/embed/abcdefghijk";
        video.Descriptions = new List<LocalizedText>
        {
            new LocalizedText("fr", "Vue embarquée complète du grand huit."),
            new LocalizedText("en", "Full front row ride."),
        };
        Mock<IParkRepository> parkRepository = new Mock<IParkRepository>(MockBehavior.Strict);
        Mock<IParkItemRepository> itemRepository = new Mock<IParkItemRepository>(MockBehavior.Strict);
        Mock<IVideoRepository> videoRepository = CreateVideoRepository(video);
        itemRepository.Setup(repository => repository.GetByIdsAsync(
                It.Is<IReadOnlyCollection<string>>(ids => ids.SequenceEqual(new[] { "item-1" })),
                It.IsAny<CancellationToken>()))
            .ReturnsAsync(new[]
            {
                new ParkItem { Id = "item-1", ParkId = "park-1", Name = "Big Coaster", IsVisible = true, AdminReviewStatus = AdminReviewStatus.Validated },
            });
        parkRepository.Setup(repository => repository.GetByIdsAsync(
                It.Is<IEnumerable<string>>(ids => ids.SequenceEqual(new[] { "park-1" })),
                It.IsAny<CancellationToken>()))
            .ReturnsAsync(new[]
            {
                new Park { Id = "park-1", Name = "Visible Park", IsVisible = true, AdminReviewStatus = AdminReviewStatus.Validated },
            });
        ParkItemVideosSitemapSectionProvider provider = new ParkItemVideosSitemapSectionProvider(parkRepository.Object, itemRepository.Object, videoRepository.Object);
        SitemapGenerationContext context = new SitemapGenerationContext { SupportedLanguages = new[] { "fr", "en" } };

        IReadOnlyCollection<SitemapUrlEntry> urls = await provider.GetUrlsAsync(context, CancellationToken.None);

        SitemapUrlEntry frenchWatch = Assert.Single(urls, url => url.RelativePath == "/fr/park/park-1/visible-park/item/item-1/big-coaster/videos/video-1/front-row-ride");
        Assert.Equal("Vue embarquée complète du grand huit.", Assert.Single(frenchWatch.Videos).Description);
        SitemapUrlEntry englishWatch = Assert.Single(urls, url => url.RelativePath == "/en/park/park-1/visible-park/item/item-1/big-coaster/videos/video-1/front-row-ride");
        Assert.Equal("Full front row ride.", Assert.Single(englishWatch.Videos).Description);
        parkRepository.VerifyAll();
        itemRepository.VerifyAll();
        videoRepository.VerifyAll();
    }

    [Fact]
    public async Task ParkItemVideosProvider_WhenPublicParkItemHasPublishedVideos_ShouldReturnListAndWatchUrls()
    {
        DateTime videoUpdatedAtUtc = new DateTime(2026, 4, 1, 0, 0, 0, DateTimeKind.Utc);
        Mock<IParkRepository> parkRepository = new Mock<IParkRepository>(MockBehavior.Strict);
        Mock<IParkItemRepository> itemRepository = new Mock<IParkItemRepository>(MockBehavior.Strict);
        Mock<IVideoRepository> videoRepository = CreateVideoRepository(
            CreateVideo("video-1", VideoOwnerType.ParkItem, "item-1", "Front Row Ride", videoUpdatedAtUtc),
            CreateVideo("video-2", VideoOwnerType.ParkItem, "item-1", "Behind the Scenes", videoUpdatedAtUtc),
            CreateVideo("hidden-item-video", VideoOwnerType.ParkItem, "hidden-item", "Hidden Item Video", new DateTime(2026, 4, 2, 0, 0, 0, DateTimeKind.Utc)),
            CreateVideo("park-video", VideoOwnerType.Park, "park-1", "Park Video", new DateTime(2026, 4, 3, 0, 0, 0, DateTimeKind.Utc)));
        itemRepository.Setup(repository => repository.GetByIdsAsync(
                It.Is<IReadOnlyCollection<string>>(ids => ids.Contains("item-1") && ids.Contains("hidden-item")),
                It.IsAny<CancellationToken>()))
            .ReturnsAsync(new[]
            {
                new ParkItem { Id = "item-1", ParkId = "park-1", Name = "Big Coaster", IsVisible = true, AdminReviewStatus = AdminReviewStatus.Validated, UpdatedAtUtc = new DateTime(2026, 3, 31, 0, 0, 0, DateTimeKind.Utc) },
                new ParkItem { Id = "hidden-item", ParkId = "park-1", Name = "Hidden Coaster", IsVisible = false, AdminReviewStatus = AdminReviewStatus.Validated },
            });
        parkRepository.Setup(repository => repository.GetByIdsAsync(
                It.Is<IEnumerable<string>>(ids => ids.SequenceEqual(new[] { "park-1" })),
                It.IsAny<CancellationToken>()))
            .ReturnsAsync(new[] { new Park { Id = "park-1", Name = "Visible Park", IsVisible = true, AdminReviewStatus = AdminReviewStatus.Validated, UpdatedAtUtc = new DateTime(2026, 3, 30, 0, 0, 0, DateTimeKind.Utc) } });
        ParkItemVideosSitemapSectionProvider provider = new ParkItemVideosSitemapSectionProvider(parkRepository.Object, itemRepository.Object, videoRepository.Object);
        SitemapGenerationContext context = new SitemapGenerationContext { SupportedLanguages = new[] { "fr", "en" } };

        IReadOnlyCollection<SitemapUrlEntry> urls = await provider.GetUrlsAsync(context, CancellationToken.None);

        Assert.Equal(6, urls.Count);
        Assert.Contains(urls, url => url.RelativePath == "/fr/park/park-1/visible-park/item/item-1/big-coaster/videos" && url.LastModifiedUtc == videoUpdatedAtUtc && url.Priority == 0.62m);
        Assert.Contains(urls, url => url.RelativePath == "/fr/park/park-1/visible-park/item/item-1/big-coaster/videos/video-1/front-row-ride" && url.LastModifiedUtc == videoUpdatedAtUtc && url.Priority == 0.6m);
        Assert.Contains(urls, static url => url.RelativePath == "/en/park/park-1/visible-park/item/item-1/big-coaster/videos");
        Assert.Contains(urls, static url => url.RelativePath == "/en/park/park-1/visible-park/item/item-1/big-coaster/videos/video-1/front-row-ride");
        Assert.DoesNotContain(urls, static url => url.RelativePath.Contains("hidden", StringComparison.OrdinalIgnoreCase));
        Assert.DoesNotContain(urls, static url => url.RelativePath.Contains("park-video", StringComparison.OrdinalIgnoreCase));
        parkRepository.VerifyAll();
        itemRepository.VerifyAll();
        videoRepository.VerifyAll();
    }

    [Fact]
    public async Task ParkItemVideosProvider_WhenVideoTargetsOneLanguage_ShouldReturnOnlyMatchingLanguageUrls()
    {
        DateTime videoUpdatedAtUtc = new DateTime(2026, 4, 1, 0, 0, 0, DateTimeKind.Utc);
        Mock<IParkRepository> parkRepository = new Mock<IParkRepository>(MockBehavior.Strict);
        Mock<IParkItemRepository> itemRepository = new Mock<IParkItemRepository>(MockBehavior.Strict);
        Mock<IVideoRepository> videoRepository = CreateVideoRepository(
            CreateVideo("video-1", VideoOwnerType.ParkItem, "item-1", "Front Row Ride", videoUpdatedAtUtc, languageCodes: new[] { "fr" }));
        itemRepository.Setup(repository => repository.GetByIdsAsync(
                It.Is<IReadOnlyCollection<string>>(ids => ids.SequenceEqual(new[] { "item-1" })),
                It.IsAny<CancellationToken>()))
            .ReturnsAsync(new[]
            {
                new ParkItem { Id = "item-1", ParkId = "park-1", Name = "Big Coaster", IsVisible = true, AdminReviewStatus = AdminReviewStatus.Validated, UpdatedAtUtc = new DateTime(2026, 3, 31, 0, 0, 0, DateTimeKind.Utc) },
            });
        parkRepository.Setup(repository => repository.GetByIdsAsync(
                It.Is<IEnumerable<string>>(ids => ids.SequenceEqual(new[] { "park-1" })),
                It.IsAny<CancellationToken>()))
            .ReturnsAsync(new[] { new Park { Id = "park-1", Name = "Visible Park", IsVisible = true, AdminReviewStatus = AdminReviewStatus.Validated, UpdatedAtUtc = new DateTime(2026, 3, 30, 0, 0, 0, DateTimeKind.Utc) } });
        ParkItemVideosSitemapSectionProvider provider = new ParkItemVideosSitemapSectionProvider(parkRepository.Object, itemRepository.Object, videoRepository.Object);
        SitemapGenerationContext context = new SitemapGenerationContext { SupportedLanguages = new[] { "fr", "en" } };

        IReadOnlyCollection<SitemapUrlEntry> urls = await provider.GetUrlsAsync(context, CancellationToken.None);

        Assert.Single(urls);
        Assert.DoesNotContain(urls, static url => url.RelativePath.EndsWith("/videos", StringComparison.OrdinalIgnoreCase));
        Assert.Contains(urls, static url => url.RelativePath == "/fr/park/park-1/visible-park/item/item-1/big-coaster/videos/video-1/front-row-ride");
        Assert.DoesNotContain(urls, static url => url.RelativePath.StartsWith("/en/", StringComparison.OrdinalIgnoreCase));
        parkRepository.VerifyAll();
        itemRepository.VerifyAll();
        videoRepository.VerifyAll();
    }

    [Fact]
    public async Task ParkItemsProvider_WhenParentParkIsNotPublicOrMissing_ShouldSkipItems()
    {
        ParkItem[] itemCandidates = new[]
        {
            CreateIndexableParkItem("item-1", "park-1", "Attraction"),
            CreateIndexableParkItem("item-2", "hidden-park", "Hidden parent"),
            CreateIndexableParkItem("item-3", "missing-park", "Orphan"),
        };
        Mock<IParkRepository> parkRepository = new Mock<IParkRepository>(MockBehavior.Strict);
        Mock<IParkItemRepository> itemRepository = new Mock<IParkItemRepository>(MockBehavior.Strict);
        SetupPublicSitemapItems(itemRepository, itemCandidates);
        parkRepository.Setup(item => item.GetByIdsAsync(It.IsAny<IEnumerable<string>>(), It.IsAny<CancellationToken>()))
            .ReturnsAsync(new[]
            {
                new Park { Id = "park-1", Name = "Visible Park", IsVisible = true, AdminReviewStatus = AdminReviewStatus.Validated },
                new Park { Id = "hidden-park", Name = "Hidden Park", IsVisible = false, AdminReviewStatus = AdminReviewStatus.Validated },
            });
        Mock<IImageRepository> imageRepository = CreateImageRepository();
        ParkItemsSitemapSectionProvider provider = new ParkItemsSitemapSectionProvider(parkRepository.Object, itemRepository.Object, imageRepository.Object);
        SitemapGenerationContext context = new SitemapGenerationContext { SupportedLanguages = new[] { "fr" } };

        IReadOnlyCollection<SitemapUrlEntry> urls = await provider.GetUrlsAsync(context, CancellationToken.None);

        Assert.Single(urls);
        Assert.Contains(urls, static url => url.RelativePath == "/fr/park/park-1/visible-park/item/item-1/attraction");
        Assert.DoesNotContain(urls, static url => url.RelativePath.Contains("hidden", StringComparison.OrdinalIgnoreCase));
        Assert.DoesNotContain(urls, static url => url.RelativePath.Contains("missing", StringComparison.OrdinalIgnoreCase));
    }

    [Theory]
    [InlineData("", "park-1", "Attraction", true, AdminReviewStatus.Validated)]
    [InlineData("item-1", "", "Attraction", true, AdminReviewStatus.Validated)]
    [InlineData("item-1", "park-1", "", true, AdminReviewStatus.Validated)]
    [InlineData("item-1", "park-1", "Attraction", false, AdminReviewStatus.Validated)]
    [InlineData("item-1", "park-1", "Attraction", true, AdminReviewStatus.NotRelevant)]
    public async Task ParkItemsProvider_WhenItemIsNotPublic_ShouldSkipItem(string id, string parkId, string name, bool isVisible, AdminReviewStatus status)
    {
        ParkItem[] itemCandidates = new[]
        {
            new ParkItem { Id = id, ParkId = parkId, Name = name, IsVisible = isVisible, AdminReviewStatus = status },
        };
        Mock<IParkRepository> parkRepository = new Mock<IParkRepository>(MockBehavior.Strict);
        Mock<IParkItemRepository> itemRepository = new Mock<IParkItemRepository>(MockBehavior.Strict);
        SetupPublicSitemapItems(itemRepository, itemCandidates);
        parkRepository.Setup(item => item.GetByIdsAsync(It.Is<IEnumerable<string>>(ids => !ids.Any()), It.IsAny<CancellationToken>()))
            .ReturnsAsync(Array.Empty<Park>());
        Mock<IImageRepository> imageRepository = CreateImageRepository();
        ParkItemsSitemapSectionProvider provider = new ParkItemsSitemapSectionProvider(parkRepository.Object, itemRepository.Object, imageRepository.Object);
        SitemapGenerationContext context = new SitemapGenerationContext { SupportedLanguages = new[] { "fr" } };

        IReadOnlyCollection<SitemapUrlEntry> urls = await provider.GetUrlsAsync(context, CancellationToken.None);

        Assert.Empty(urls);
    }

    [Fact]
    public async Task ParkItemsProvider_WhenMultipleVisibleItemsShareParents_ShouldReturnOnlyIndexableWithoutDuplicates()
    {
        ParkItem[] itemCandidates = new[]
        {
            CreateIndexableParkItem("item-1", "park-2", "Wood Coaster", ParkItemCategory.Attraction, ParkItemType.RollerCoaster),
            CreateIndexableParkItem("item-2", "park-1", "Water Ride", ParkItemCategory.Attraction, ParkItemType.WaterRide),
            CreateIndexableParkItem("item-3", "park-2", "Dark Ride", ParkItemCategory.Attraction, ParkItemType.DarkRide),
            CreateIndexableParkItem("item-4", "park-1", "Main Restaurant", ParkItemCategory.Restaurant, ParkItemType.Restaurant),
            CreateIndexableParkItem("item-5", "park-2", "Guest Services", ParkItemCategory.Service, ParkItemType.Service),
        };
        Mock<IParkRepository> parkRepository = new Mock<IParkRepository>(MockBehavior.Strict);
        Mock<IParkItemRepository> itemRepository = new Mock<IParkItemRepository>(MockBehavior.Strict);
        SetupPublicSitemapItems(itemRepository, itemCandidates);
        parkRepository.Setup(item => item.GetByIdsAsync(It.IsAny<IEnumerable<string>>(), It.IsAny<CancellationToken>()))
            .ReturnsAsync(new[]
            {
                new Park { Id = "park-1", Name = "Water Park", IsVisible = true, AdminReviewStatus = AdminReviewStatus.Validated },
                new Park { Id = "park-2", Name = "Theme Park", IsVisible = true, AdminReviewStatus = AdminReviewStatus.Validated },
            });
        Mock<IImageRepository> imageRepository = CreateImageRepository();
        ParkItemsSitemapSectionProvider provider = new ParkItemsSitemapSectionProvider(parkRepository.Object, itemRepository.Object, imageRepository.Object);
        SitemapGenerationContext context = new SitemapGenerationContext { SupportedLanguages = new[] { "fr" } };

        IReadOnlyCollection<SitemapUrlEntry> urls = await provider.GetUrlsAsync(context, CancellationToken.None);

        Assert.Equal(3, urls.Count);
        Assert.Equal(urls.Count, urls.Select(static url => url.RelativePath).Distinct(StringComparer.OrdinalIgnoreCase).Count());
        Assert.Contains(urls, static url => url.RelativePath == "/fr/park/park-2/theme-park/item/item-1/wood-coaster");
        Assert.Contains(urls, static url => url.RelativePath == "/fr/park/park-1/water-park/item/item-2/water-ride");
        Assert.Contains(urls, static url => url.RelativePath == "/fr/park/park-2/theme-park/item/item-3/dark-ride");
        Assert.DoesNotContain(urls, static url => url.RelativePath.Contains("main-restaurant", StringComparison.OrdinalIgnoreCase));
        Assert.DoesNotContain(urls, static url => url.RelativePath.Contains("guest-services", StringComparison.OrdinalIgnoreCase));
    }

    [Fact]
    public async Task ParkItemsProvider_WhenMoreThanTwelvePublicItemsExist_ShouldReturnEveryIndexableCandidate()
    {
        List<ParkItem> itemCandidates = Enumerable.Range(1, 23)
            .Select(static index => CreateIndexableParkItem(
                $"item-{index:D2}",
                "park-1",
                $"Visible Item {index:D2}",
                index % 3 == 0 ? ParkItemCategory.Restaurant : ParkItemCategory.Attraction,
                index % 3 == 0 ? ParkItemType.Restaurant : ParkItemType.FlatRide))
            .ToList();
        Mock<IParkRepository> parkRepository = new Mock<IParkRepository>(MockBehavior.Strict);
        Mock<IParkItemRepository> itemRepository = new Mock<IParkItemRepository>(MockBehavior.Strict);
        SetupPublicSitemapItems(itemRepository, itemCandidates);
        parkRepository.Setup(item => item.GetByIdsAsync(It.Is<IEnumerable<string>>(ids => ids.SequenceEqual(new[] { "park-1" })), It.IsAny<CancellationToken>()))
            .ReturnsAsync(new[] { new Park { Id = "park-1", Name = "Visible Park", IsVisible = true, AdminReviewStatus = AdminReviewStatus.Validated } });
        Mock<IImageRepository> imageRepository = CreateImageRepository();
        ParkItemsSitemapSectionProvider provider = new ParkItemsSitemapSectionProvider(parkRepository.Object, itemRepository.Object, imageRepository.Object);
        SitemapGenerationContext context = new SitemapGenerationContext { SupportedLanguages = new[] { "fr" } };

        IReadOnlyCollection<SitemapUrlEntry> urls = await provider.GetUrlsAsync(context, CancellationToken.None);

        Assert.Equal(16, urls.Count);
        Assert.Equal(urls.Count, urls.Select(static url => url.RelativePath).Distinct(StringComparer.OrdinalIgnoreCase).Count());
        Assert.Contains(urls, static url => url.RelativePath == "/fr/park/park-1/visible-park/item/item-01/visible-item-01");
        Assert.Contains(urls, static url => url.RelativePath == "/fr/park/park-1/visible-park/item/item-23/visible-item-23");
        Assert.DoesNotContain(urls, static url => url.RelativePath.Contains("item-03", StringComparison.OrdinalIgnoreCase));
    }

    [Fact]
    public async Task ParkItemsProvider_WhenParentParkIsOutsideFirstParkPage_ShouldStillReturnItemUrl()
    {
        ParkItem[] itemCandidates = new[]
        {
            CreateIndexableParkItem("item-99", "park-99", "Late Attraction"),
        };
        Mock<IParkRepository> parkRepository = new Mock<IParkRepository>(MockBehavior.Strict);
        Mock<IParkItemRepository> itemRepository = new Mock<IParkItemRepository>(MockBehavior.Strict);
        SetupPublicSitemapItems(itemRepository, itemCandidates);
        parkRepository.Setup(item => item.GetByIdsAsync(It.Is<IEnumerable<string>>(ids => ids.SequenceEqual(new[] { "park-99" })), It.IsAny<CancellationToken>()))
            .ReturnsAsync(new[] { new Park { Id = "park-99", Name = "Late Park", IsVisible = true, AdminReviewStatus = AdminReviewStatus.Validated } });
        Mock<IImageRepository> imageRepository = CreateImageRepository();
        ParkItemsSitemapSectionProvider provider = new ParkItemsSitemapSectionProvider(parkRepository.Object, itemRepository.Object, imageRepository.Object);
        SitemapGenerationContext context = new SitemapGenerationContext { SupportedLanguages = new[] { "fr" } };

        IReadOnlyCollection<SitemapUrlEntry> urls = await provider.GetUrlsAsync(context, CancellationToken.None);

        Assert.Single(urls);
        Assert.Contains(urls, static url => url.RelativePath == "/fr/park/park-99/late-park/item/item-99/late-attraction");
        parkRepository.Verify(repository => repository.GetPageAsync(It.IsAny<int>(), It.IsAny<int>(), It.IsAny<bool>(), It.IsAny<bool?>(), It.IsAny<AdminReviewStatus?>(), It.IsAny<ParkType?>(), It.IsAny<string?>(), It.IsAny<bool?>(), It.IsAny<ClosedEntityFilter>(), It.IsAny<CancellationToken>(), It.IsAny<ParkAdminSortField>(), It.IsAny<bool>(), It.IsAny<ParkAudienceClassificationFilter?>()), Times.Never);
    }

    [Theory]
    [InlineData(ParkItemCategory.Attraction, ParkItemType.FlatRide, true)]
    [InlineData(ParkItemCategory.Show, ParkItemType.Show, true)]
    [InlineData(ParkItemCategory.Animal, ParkItemType.AnimalExhibit, true)]
    [InlineData(ParkItemCategory.Restaurant, ParkItemType.Restaurant, false)]
    [InlineData(ParkItemCategory.Shop, ParkItemType.Shop, false)]
    [InlineData(ParkItemCategory.Service, ParkItemType.Service, false)]
    [InlineData(ParkItemCategory.Transport, ParkItemType.Transport, false)]
    [InlineData(ParkItemCategory.Hotel, ParkItemType.Hotel, false)]
    public async Task ParkItemsProvider_WhenCategoryIsNotExperience_ShouldSkipItemEvenWhenRich(
        ParkItemCategory category,
        ParkItemType type,
        bool expected)
    {
        ParkItem[] itemCandidates = new[] { CreateIndexableParkItem("item-1", "park-1", "Rich Item", category, type) };
        Mock<IParkRepository> parkRepository = new Mock<IParkRepository>(MockBehavior.Strict);
        Mock<IParkItemRepository> itemRepository = new Mock<IParkItemRepository>(MockBehavior.Strict);
        Mock<IImageRepository> imageRepository = CreateImageRepository(
            CreateImage("image-1", ImageOwnerType.ParkItem, "item-1", ImageCategory.ParkItem));
        SetupPublicSitemapItems(itemRepository, itemCandidates);
        parkRepository.Setup(item => item.GetByIdsAsync(It.IsAny<IEnumerable<string>>(), It.IsAny<CancellationToken>()))
            .ReturnsAsync(new[] { new Park { Id = "park-1", Name = "Visible Park", IsVisible = true, AdminReviewStatus = AdminReviewStatus.Validated } });
        ParkItemsSitemapSectionProvider provider = new ParkItemsSitemapSectionProvider(parkRepository.Object, itemRepository.Object, imageRepository.Object);
        SitemapGenerationContext context = new SitemapGenerationContext { SupportedLanguages = new[] { "fr" } };

        IReadOnlyCollection<SitemapUrlEntry> urls = await provider.GetUrlsAsync(context, CancellationToken.None);

        Assert.Equal(expected, urls.Count == 1);
    }

    [Fact]
    public async Task ParkItemsProvider_WhenDescriptionIsLongEnoughInOneLanguageOnly_ShouldReturnOnlyThatLanguage()
    {
        ParkItem item = CreateIndexableParkItem("item-1", "park-1", "Bilingual Ride");
        item.Descriptions = new List<LocalizedText>
        {
            new LocalizedText("fr", new string('a', 300)),
            new LocalizedText("en", new string('b', 299)),
        };
        Mock<IParkRepository> parkRepository = new Mock<IParkRepository>(MockBehavior.Strict);
        Mock<IParkItemRepository> itemRepository = new Mock<IParkItemRepository>(MockBehavior.Strict);
        Mock<IImageRepository> imageRepository = CreateImageRepository();
        SetupPublicSitemapItems(itemRepository, new[] { item });
        parkRepository.Setup(repository => repository.GetByIdsAsync(It.IsAny<IEnumerable<string>>(), It.IsAny<CancellationToken>()))
            .ReturnsAsync(new[] { new Park { Id = "park-1", Name = "Visible Park", IsVisible = true, AdminReviewStatus = AdminReviewStatus.Validated } });
        ParkItemsSitemapSectionProvider provider = new ParkItemsSitemapSectionProvider(parkRepository.Object, itemRepository.Object, imageRepository.Object);
        SitemapGenerationContext context = new SitemapGenerationContext { SupportedLanguages = new[] { "fr", "en" } };

        IReadOnlyCollection<SitemapUrlEntry> urls = await provider.GetUrlsAsync(context, CancellationToken.None);

        Assert.Single(urls);
        Assert.Contains(urls, static url => url.RelativePath.StartsWith("/fr/", StringComparison.Ordinal));
    }

    [Fact]
    public async Task ParkItemsProvider_WhenItemHasPhotoOrTechnicalCharacteristics_ShouldReturnUrlOtherwiseSkip()
    {
        ParkItem photoOnly = CreateIndexableParkItem("item-photo", "park-1", "Photo Ride");
        photoOnly.AttractionDetails = new AttractionDetails();
        ParkItem technicalOnly = CreateIndexableParkItem("item-technical", "park-1", "Technical Ride");
        ParkItem neither = CreateIndexableParkItem("item-neither", "park-1", "Bare Ride");
        neither.AttractionDetails = new AttractionDetails();
        Mock<IParkRepository> parkRepository = new Mock<IParkRepository>(MockBehavior.Strict);
        Mock<IParkItemRepository> itemRepository = new Mock<IParkItemRepository>(MockBehavior.Strict);
        Mock<IImageRepository> imageRepository = CreateImageRepository(
            CreateImage("image-1", ImageOwnerType.ParkItem, "item-photo", ImageCategory.ParkItem));
        SetupPublicSitemapItems(itemRepository, new[] { photoOnly, technicalOnly, neither });
        parkRepository.Setup(repository => repository.GetByIdsAsync(It.IsAny<IEnumerable<string>>(), It.IsAny<CancellationToken>()))
            .ReturnsAsync(new[] { new Park { Id = "park-1", Name = "Visible Park", IsVisible = true, AdminReviewStatus = AdminReviewStatus.Validated } });
        ParkItemsSitemapSectionProvider provider = new ParkItemsSitemapSectionProvider(parkRepository.Object, itemRepository.Object, imageRepository.Object);
        SitemapGenerationContext context = new SitemapGenerationContext { SupportedLanguages = new[] { "fr" } };

        IReadOnlyCollection<SitemapUrlEntry> urls = await provider.GetUrlsAsync(context, CancellationToken.None);

        Assert.Equal(2, urls.Count);
        Assert.Contains(urls, static url => url.RelativePath.Contains("item-photo", StringComparison.Ordinal));
        Assert.Contains(urls, static url => url.RelativePath.Contains("item-technical", StringComparison.Ordinal));
        Assert.DoesNotContain(urls, static url => url.RelativePath.Contains("item-neither", StringComparison.Ordinal));
    }

    [Fact]
    public async Task ParkItemsProvider_WhenItemIsNotPublishableOrClosedDefinitively_ShouldSkipButKeepRemoved()
    {
        ParkItem notPublishable = CreateIndexableParkItem("item-generic", "park-1", "Generic Ride", ParkItemCategory.Attraction, ParkItemType.Attraction);
        ParkItem closed = CreateIndexableParkItem("item-closed", "park-1", "Closed Ride");
        closed.AttractionDetails!.Status = ParkItemStatusNormalizer.ClosedDefinitively;
        ParkItem removed = CreateIndexableParkItem("item-removed", "park-1", "Removed Ride");
        removed.AttractionDetails!.Status = ParkItemStatusNormalizer.Removed;
        Mock<IParkRepository> parkRepository = new Mock<IParkRepository>(MockBehavior.Strict);
        Mock<IParkItemRepository> itemRepository = new Mock<IParkItemRepository>(MockBehavior.Strict);
        Mock<IImageRepository> imageRepository = CreateImageRepository();
        SetupPublicSitemapItems(itemRepository, new[] { notPublishable, closed, removed });
        parkRepository.Setup(repository => repository.GetByIdsAsync(It.IsAny<IEnumerable<string>>(), It.IsAny<CancellationToken>()))
            .ReturnsAsync(new[] { new Park { Id = "park-1", Name = "Visible Park", IsVisible = true, AdminReviewStatus = AdminReviewStatus.Validated } });
        ParkItemsSitemapSectionProvider provider = new ParkItemsSitemapSectionProvider(parkRepository.Object, itemRepository.Object, imageRepository.Object);
        SitemapGenerationContext context = new SitemapGenerationContext { SupportedLanguages = new[] { "fr" } };

        IReadOnlyCollection<SitemapUrlEntry> urls = await provider.GetUrlsAsync(context, CancellationToken.None);

        Assert.Single(urls);
        Assert.Contains(urls, static url => url.RelativePath.Contains("item-removed", StringComparison.Ordinal));
    }

    [Fact]
    public async Task StandaloneAttractionsProvider_WhenRepositoryReturnsMixedCandidates_ShouldReturnOnlyPublicStandaloneAttractions()
    {
        DateTime updatedAtUtc = new DateTime(2026, 7, 16, 0, 0, 0, DateTimeKind.Utc);
        StandaloneAttraction[] attractions = new[]
        {
            new StandaloneAttraction { Id = "standalone-1", Name = "Bardonecchia Alpine Coaster", IsVisible = true, AdminReviewStatus = AdminReviewStatus.Validated, UpdatedAtUtc = updatedAtUtc },
            new StandaloneAttraction { Id = "hidden", Name = "Hidden Alpine Coaster", IsVisible = false, AdminReviewStatus = AdminReviewStatus.Validated },
            new StandaloneAttraction { Id = "closed", Name = "Closed Alpine Coaster", IsVisible = true, AdminReviewStatus = AdminReviewStatus.Validated, AttractionDetails = new AttractionDetails { Status = ParkItemStatusNormalizer.ClosedDefinitively } },
        };
        Mock<IStandaloneAttractionRepository> repository = new Mock<IStandaloneAttractionRepository>(MockBehavior.Strict);
        repository
            .Setup(item => item.GetPublicSitemapCandidatesAsync(50000, It.IsAny<CancellationToken>()))
            .ReturnsAsync(attractions);
        StandaloneAttractionsSitemapSectionProvider provider = new StandaloneAttractionsSitemapSectionProvider(repository.Object);
        SitemapGenerationContext context = new SitemapGenerationContext { SupportedLanguages = new[] { "fr", "en" } };

        IReadOnlyCollection<SitemapUrlEntry> urls = await provider.GetUrlsAsync(context, CancellationToken.None);

        Assert.Equal(2, urls.Count);
        Assert.Contains(urls, url => url.RelativePath == "/fr/attraction/standalone-1/bardonecchia-alpine-coaster" && url.LastModifiedUtc == updatedAtUtc && url.Priority == 0.72m);
        Assert.Contains(urls, static url => url.RelativePath == "/en/attraction/standalone-1/bardonecchia-alpine-coaster");
        Assert.DoesNotContain(urls, static url => url.RelativePath.Contains("hidden", StringComparison.OrdinalIgnoreCase));
        Assert.DoesNotContain(urls, static url => url.RelativePath.Contains("closed", StringComparison.OrdinalIgnoreCase));
        repository.VerifyAll();
    }

    [Fact]
    public async Task ParkImagesProvider_WhenPublicParkHasFewerThanThreePublishedImages_ShouldSkipImagesUrl()
    {
        CancellationToken cancellationToken = new CancellationTokenSource().Token;
        Park[] parks = new[]
        {
            new Park { Id = "park-1", Name = "Visible Park", IsVisible = true, AdminReviewStatus = AdminReviewStatus.Validated },
        };
        Mock<IParkRepository> parkRepository = new Mock<IParkRepository>(MockBehavior.Strict);
        Mock<IParkItemRepository> itemRepository = new Mock<IParkItemRepository>(MockBehavior.Strict);
        Mock<IImageRepository> imageRepository = CreateImageRepository(
            CreateImage("image-park-1", ImageOwnerType.Park, "park-1", ImageCategory.Park),
            CreateImage("image-park-2", ImageOwnerType.Park, "park-1", ImageCategory.Park));
        SetupPublicSitemapParks(parkRepository, parks);
        SetupPublicSitemapItems(itemRepository, Array.Empty<ParkItem>());
        ParkImagesSitemapSectionProvider provider = new ParkImagesSitemapSectionProvider(parkRepository.Object, itemRepository.Object, imageRepository.Object);
        SitemapGenerationContext context = new SitemapGenerationContext { SupportedLanguages = new[] { "fr" } };

        IReadOnlyCollection<SitemapUrlEntry> urls = await provider.GetUrlsAsync(context, cancellationToken);

        Assert.Empty(urls);
        parkRepository.VerifyAll();
        itemRepository.VerifyAll();
        imageRepository.VerifyAll();
    }

    [Fact]
    public async Task ParkItemImagesProvider_WhenPublicItemHasFewerThanThreePublishedImages_ShouldSkipImagesUrl()
    {
        ParkItem[] itemCandidates = new[]
        {
            new ParkItem { Id = "item-1", ParkId = "park-1", Name = "Attraction familiale", IsVisible = true, AdminReviewStatus = AdminReviewStatus.Validated },
        };
        Mock<IParkRepository> parkRepository = new Mock<IParkRepository>(MockBehavior.Strict);
        Mock<IParkItemRepository> itemRepository = new Mock<IParkItemRepository>(MockBehavior.Strict);
        Mock<IImageRepository> imageRepository = CreateImageRepository(
            CreateImage("image-item-1", ImageOwnerType.ParkItem, "item-1", ImageCategory.ParkItem),
            CreateImage("image-item-2", ImageOwnerType.ParkItem, "item-1", ImageCategory.ParkItem));
        SetupPublicSitemapItems(itemRepository, itemCandidates);
        parkRepository.Setup(item => item.GetByIdsAsync(It.Is<IEnumerable<string>>(ids => ids.SequenceEqual(new[] { "park-1" })), It.IsAny<CancellationToken>()))
            .ReturnsAsync(new[] { new Park { Id = "park-1", Name = "Visible Park", IsVisible = true, AdminReviewStatus = AdminReviewStatus.Validated } });
        ParkItemImagesSitemapSectionProvider provider = new ParkItemImagesSitemapSectionProvider(parkRepository.Object, itemRepository.Object, imageRepository.Object);
        SitemapGenerationContext context = new SitemapGenerationContext { SupportedLanguages = new[] { "fr" } };

        IReadOnlyCollection<SitemapUrlEntry> urls = await provider.GetUrlsAsync(context, CancellationToken.None);

        Assert.Empty(urls);
        parkRepository.VerifyAll();
        itemRepository.VerifyAll();
        imageRepository.VerifyAll();
    }

    [Fact]
    public async Task ReferencesProvider_WhenManufacturerIsHidden_ShouldSkipManufacturerUrl()
    {
        Mock<IParkOperatorRepository> operatorRepository = new Mock<IParkOperatorRepository>(MockBehavior.Strict);
        Mock<IParkFounderRepository> founderRepository = new Mock<IParkFounderRepository>(MockBehavior.Strict);
        Mock<IAttractionManufacturerRepository> manufacturerRepository = new Mock<IAttractionManufacturerRepository>(MockBehavior.Strict);
        operatorRepository
            .Setup(repository => repository.GetAllAsync(It.IsAny<CancellationToken>()))
            .ReturnsAsync(Array.Empty<ParkOperator>());
        founderRepository
            .Setup(repository => repository.GetAllAsync(It.IsAny<CancellationToken>()))
            .ReturnsAsync(Array.Empty<ParkFounder>());
        manufacturerRepository
            .Setup(repository => repository.GetAllAsync(It.IsAny<CancellationToken>()))
            .ReturnsAsync(new[]
            {
                new AttractionManufacturer { Id = "manufacturer-visible", Name = "Visible Maker", IsVisible = true, AdminReviewStatus = AdminReviewStatus.Validated, Biography = new List<LocalizedText> { new LocalizedText("fr", new string('a', 320)) } },
                new AttractionManufacturer { Id = "manufacturer-hidden", Name = "Hidden Maker", IsVisible = false, AdminReviewStatus = AdminReviewStatus.Validated },
            });
        Mock<IParkRepository> parkRepository = new Mock<IParkRepository>(MockBehavior.Strict);
        Mock<IParkItemRepository> parkItemRepository = new Mock<IParkItemRepository>(MockBehavior.Strict);
        SetupPublicSitemapParks(parkRepository, Array.Empty<Park>());
        parkItemRepository
            .Setup(repository => repository.GetAttractionCountsByManufacturerIdsAsync(
                It.Is<IEnumerable<string>>(ids => ids.SequenceEqual(new[] { "manufacturer-visible" })),
                It.IsAny<CancellationToken>(),
                false))
            .ReturnsAsync(new Dictionary<string, int> { ["manufacturer-visible"] = 3 });
        ReferencesSitemapSectionProvider provider = new ReferencesSitemapSectionProvider(
            operatorRepository.Object,
            founderRepository.Object,
            manufacturerRepository.Object,
            parkRepository.Object,
            parkItemRepository.Object);
        SitemapGenerationContext context = new SitemapGenerationContext { SupportedLanguages = new[] { "fr" } };

        IReadOnlyCollection<SitemapUrlEntry> urls = await provider.GetUrlsAsync(context, CancellationToken.None);

        Assert.Contains(urls, static url => url.RelativePath == "/fr/park-manufacturer/manufacturer-visible/visible-maker");
        Assert.DoesNotContain(urls, static url => url.RelativePath == "/fr/park-manufacturer/manufacturer-hidden/hidden-maker");
        operatorRepository.VerifyAll();
        founderRepository.VerifyAll();
        manufacturerRepository.VerifyAll();
        parkRepository.VerifyAll();
        parkItemRepository.VerifyAll();
    }

    [Fact]
    public async Task ReferencesProvider_WhenReferenceHasTooFewLinks_ShouldSkipReferenceUrl()
    {
        Mock<IParkOperatorRepository> operatorRepository = new Mock<IParkOperatorRepository>(MockBehavior.Strict);
        Mock<IParkFounderRepository> founderRepository = new Mock<IParkFounderRepository>(MockBehavior.Strict);
        Mock<IAttractionManufacturerRepository> manufacturerRepository = new Mock<IAttractionManufacturerRepository>(MockBehavior.Strict);
        operatorRepository
            .Setup(repository => repository.GetAllAsync(It.IsAny<CancellationToken>()))
            .ReturnsAsync(new[]
            {
                new ParkOperator { Id = "operator-1", Name = "Big Operator", AdminReviewStatus = AdminReviewStatus.Validated, Description = new List<LocalizedText> { new LocalizedText("fr", new string('a', 320)) } },
            });
        founderRepository
            .Setup(repository => repository.GetAllAsync(It.IsAny<CancellationToken>()))
            .ReturnsAsync(new[]
            {
                new ParkFounder { Id = "founder-1", Name = "Jane Founder", Biography = new List<LocalizedText> { new LocalizedText("fr", new string('b', 320)) } },
            });
        manufacturerRepository
            .Setup(repository => repository.GetAllAsync(It.IsAny<CancellationToken>()))
            .ReturnsAsync(Array.Empty<AttractionManufacturer>());
        Mock<IParkRepository> parkRepository = new Mock<IParkRepository>(MockBehavior.Strict);
        Mock<IParkItemRepository> parkItemRepository = new Mock<IParkItemRepository>(MockBehavior.Strict);
        SetupPublicSitemapParks(parkRepository, new[]
        {
            new Park { Id = "park-1", Name = "Park One", IsVisible = true, AdminReviewStatus = AdminReviewStatus.Validated, OperatorId = "operator-1", FounderId = "founder-1" },
            new Park { Id = "park-2", Name = "Park Two", IsVisible = true, AdminReviewStatus = AdminReviewStatus.Validated, OperatorId = "operator-1", FounderId = "founder-1" },
            new Park { Id = "park-3", Name = "Park Three", IsVisible = true, AdminReviewStatus = AdminReviewStatus.Validated, OperatorId = "operator-1" },
        });
        ReferencesSitemapSectionProvider provider = new ReferencesSitemapSectionProvider(
            operatorRepository.Object,
            founderRepository.Object,
            manufacturerRepository.Object,
            parkRepository.Object,
            parkItemRepository.Object);
        SitemapGenerationContext context = new SitemapGenerationContext { SupportedLanguages = new[] { "fr" } };

        IReadOnlyCollection<SitemapUrlEntry> urls = await provider.GetUrlsAsync(context, CancellationToken.None);

        // Exploitant : 3 parcs publics et description réelle -> indexable.
        // Fondateur : seulement 2 parcs publics -> exclu malgré la biographie.
        Assert.Contains(urls, static url => url.RelativePath == "/fr/park-operator/operator-1/big-operator");
        Assert.DoesNotContain(urls, static url => url.RelativePath.Contains("founder-1", StringComparison.OrdinalIgnoreCase));
        operatorRepository.VerifyAll();
        founderRepository.VerifyAll();
        manufacturerRepository.VerifyAll();
        parkRepository.VerifyAll();
        parkItemRepository.VerifyAll();
    }

    [Fact]
    public async Task HistoryTimelinesProvider_WhenOnlyLegacyNarrativesExist_ShouldNotActivateParkExplorer()
    {
        DateTime olderUpdate = new DateTime(2026, 1, 2, 0, 0, 0, DateTimeKind.Utc);
        DateTime newerUpdate = new DateTime(2026, 2, 3, 0, 0, 0, DateTimeKind.Utc);
        HistoryEvent[] events = new[]
        {
            new HistoryEvent
            {
                Id = "park-opening",
                Key = "park-opening",
                EntityType = HistoryEntityType.Park,
                OwnerId = "park-1",
                ParkId = "park-1",
                Year = 1987,
                EventType = ParkHistoryEventType.Opening.ToString(),
                IsVisible = true,
                UpdatedAtUtc = olderUpdate,
            },
            new HistoryEvent
            {
                Id = "park-major",
                Key = "park-major",
                EntityType = HistoryEntityType.Park,
                OwnerId = "park-1",
                ParkId = "park-1",
                Year = 1988,
                EventType = ParkHistoryEventType.OperatorChange.ToString(),
                IsMajor = true,
                IsVisible = true,
                UpdatedAtUtc = newerUpdate,
                Article = new HistoryArticle { IsPublished = true },
            },
            new HistoryEvent
            {
                Id = "item-opening",
                Key = "item-opening",
                EntityType = HistoryEntityType.ParkItem,
                OwnerId = "item-1",
                ParkId = "park-1",
                ParkItemId = "item-1",
                ContextParkId = "park-1",
                Year = 1987,
                EventType = ParkItemHistoryEventType.Opening.ToString(),
                IsVisible = true,
                UpdatedAtUtc = olderUpdate,
            },
        };
        Park[] parks = new[]
        {
            new Park { Id = "park-1", Name = "Mirapolis", IsVisible = true, AdminReviewStatus = AdminReviewStatus.Validated },
        };
        ParkItem[] items = new[]
        {
            new ParkItem { Id = "item-1", ParkId = "park-1", Name = "Mira Looping", IsVisible = true, AdminReviewStatus = AdminReviewStatus.Validated },
        };
        Mock<IHistoryEventRepository> historyRepository = new Mock<IHistoryEventRepository>(MockBehavior.Strict);
        Mock<IParkRepository> parkRepository = new Mock<IParkRepository>(MockBehavior.Strict);
        Mock<IParkItemRepository> itemRepository = new Mock<IParkItemRepository>(MockBehavior.Strict);
        historyRepository
            .Setup(repository => repository.GetPublicVisibleEventsAsync(50000, It.IsAny<CancellationToken>()))
            .ReturnsAsync(events);
        itemRepository
            .Setup(repository => repository.GetByIdsAsync(It.Is<IReadOnlyCollection<string>>(ids => ids.SequenceEqual(new[] { "item-1" })), It.IsAny<CancellationToken>()))
            .ReturnsAsync(items);
        parkRepository
            .Setup(repository => repository.GetByIdsAsync(It.Is<IEnumerable<string>>(ids => ids.OrderBy(id => id).SequenceEqual(new[] { "park-1" })), It.IsAny<CancellationToken>()))
            .ReturnsAsync(parks);
        SetupPublicHistorySitemapParks(parkRepository, parks);
        SetupPublicSitemapItems(itemRepository, items);
        HistoryTimelinesSitemapSectionProvider provider = new HistoryTimelinesSitemapSectionProvider(
            historyRepository.Object,
            parkRepository.Object,
            itemRepository.Object);
        SitemapGenerationContext context = new SitemapGenerationContext { SupportedLanguages = new[] { "fr", "en" } };

        IReadOnlyCollection<SitemapUrlEntry> urls = await provider.GetUrlsAsync(context, CancellationToken.None);

        Assert.Empty(urls);
        Assert.DoesNotContain(urls, static url => url.RelativePath.Contains("/item/item-1/", StringComparison.OrdinalIgnoreCase));
        Assert.DoesNotContain(urls, static url => url.RelativePath.Contains("park-major", StringComparison.OrdinalIgnoreCase));
        historyRepository.VerifyAll();
        parkRepository.VerifyAll();
        itemRepository.VerifyAll();
    }

    [Fact]
    public async Task HistoryTimelinesProvider_WhenOnlyLegacyLifecycleDatesExist_ShouldNotActivateParkExplorer()
    {
        DateTime updatedAtUtc = new DateTime(2026, 4, 5, 0, 0, 0, DateTimeKind.Utc);
        Park[] parks = new[]
        {
            new Park
            {
                Id = "park-1",
                Name = "Mirapolis",
                IsVisible = true,
                AdminReviewStatus = AdminReviewStatus.Validated,
                OpeningDate = new DateTime(1987, 5, 20),
                OpeningDateText = "1987-05-20",
                ClosingDate = new DateTime(1991, 10, 20),
                ClosingDateText = "1991-10-20",
                UpdatedAtUtc = updatedAtUtc,
            },
        };
        Mock<IHistoryEventRepository> historyRepository = new Mock<IHistoryEventRepository>(MockBehavior.Strict);
        Mock<IParkRepository> parkRepository = new Mock<IParkRepository>(MockBehavior.Strict);
        Mock<IParkItemRepository> itemRepository = new Mock<IParkItemRepository>(MockBehavior.Strict);
        historyRepository
            .Setup(repository => repository.GetPublicVisibleEventsAsync(50000, It.IsAny<CancellationToken>()))
            .ReturnsAsync(Array.Empty<HistoryEvent>());
        SetupPublicHistorySitemapParks(parkRepository, parks);
        SetupPublicSitemapItems(itemRepository, Array.Empty<ParkItem>());
        itemRepository
            .Setup(repository => repository.GetByIdsAsync(It.Is<IReadOnlyCollection<string>>(ids => ids.Count == 0), It.IsAny<CancellationToken>()))
            .ReturnsAsync(Array.Empty<ParkItem>());
        parkRepository
            .Setup(repository => repository.GetByIdsAsync(It.Is<IEnumerable<string>>(ids => ids.SequenceEqual(new[] { "park-1" })), It.IsAny<CancellationToken>()))
            .ReturnsAsync(parks);
        HistoryTimelinesSitemapSectionProvider provider = new HistoryTimelinesSitemapSectionProvider(
            historyRepository.Object,
            parkRepository.Object,
            itemRepository.Object);
        SitemapGenerationContext context = new SitemapGenerationContext { SupportedLanguages = new[] { "fr", "en" } };

        IReadOnlyCollection<SitemapUrlEntry> urls = await provider.GetUrlsAsync(context, CancellationToken.None);

        Assert.Empty(urls);
        historyRepository.VerifyAll();
        parkRepository.VerifyAll();
        itemRepository.VerifyAll();
    }

    [Fact]
    public async Task HistoryTimelinesProvider_WhenOnlyItemLifecycleDatesExist_ShouldSkipItemTimelineWithoutSubstance()
    {
        DateTime updatedAtUtc = new DateTime(2026, 4, 6, 0, 0, 0, DateTimeKind.Utc);
        Park[] parks = new[]
        {
            new Park { Id = "park-1", Name = "Mirapolis", IsVisible = true, AdminReviewStatus = AdminReviewStatus.Validated },
        };
        ParkItem[] items = new[]
        {
            new ParkItem
            {
                Id = "item-1",
                ParkId = "park-1",
                Name = "Mira Looping",
                IsVisible = true,
                AdminReviewStatus = AdminReviewStatus.Validated,
                UpdatedAtUtc = updatedAtUtc,
                AttractionDetails = new AttractionDetails
                {
                    OpeningDate = new DateTime(1988, 1, 1),
                    OpeningDateText = "1988",
                    ClosingDate = new DateTime(1991, 1, 1),
                    ClosingDateText = "1991",
                },
            },
        };
        Mock<IHistoryEventRepository> historyRepository = new Mock<IHistoryEventRepository>(MockBehavior.Strict);
        Mock<IParkRepository> parkRepository = new Mock<IParkRepository>(MockBehavior.Strict);
        Mock<IParkItemRepository> itemRepository = new Mock<IParkItemRepository>(MockBehavior.Strict);
        historyRepository
            .Setup(repository => repository.GetPublicVisibleEventsAsync(50000, It.IsAny<CancellationToken>()))
            .ReturnsAsync(Array.Empty<HistoryEvent>());
        SetupPublicHistorySitemapParks(parkRepository, parks);
        SetupPublicSitemapItems(itemRepository, items);
        itemRepository
            .Setup(repository => repository.GetByIdsAsync(It.Is<IReadOnlyCollection<string>>(ids => ids.SequenceEqual(new[] { "item-1" })), It.IsAny<CancellationToken>()))
            .ReturnsAsync(items);
        parkRepository
            .Setup(repository => repository.GetByIdsAsync(It.Is<IEnumerable<string>>(ids => ids.SequenceEqual(new[] { "park-1" })), It.IsAny<CancellationToken>()))
            .ReturnsAsync(parks);
        HistoryTimelinesSitemapSectionProvider provider = new HistoryTimelinesSitemapSectionProvider(
            historyRepository.Object,
            parkRepository.Object,
            itemRepository.Object);
        SitemapGenerationContext context = new SitemapGenerationContext { SupportedLanguages = new[] { "fr" } };

        IReadOnlyCollection<SitemapUrlEntry> urls = await provider.GetUrlsAsync(context, CancellationToken.None);

        // Les événements automatiques de cycle de vie n'ont aucun résumé :
        // sans substance rédactionnelle, la chronologie sort du sitemap.
        Assert.Empty(urls);
        historyRepository.VerifyAll();
        parkRepository.VerifyAll();
        itemRepository.VerifyAll();
    }

    [Fact]
    public async Task HistoryTimelinesProvider_WhenItemEventsHaveSummaries_ShouldReturnItemTimelineOnlyInSubstantiveLanguages()
    {
        DateTime updatedAtUtc = new DateTime(2026, 4, 7, 0, 0, 0, DateTimeKind.Utc);
        HistoryEvent[] events = new[]
        {
            new HistoryEvent
            {
                Id = "item-opening",
                Key = "item-opening",
                EntityType = HistoryEntityType.ParkItem,
                OwnerId = "item-1",
                ParkId = "park-1",
                ParkItemId = "item-1",
                ContextParkId = "park-1",
                Year = 1987,
                EventType = ParkItemHistoryEventType.Opening.ToString(),
                IsVisible = true,
                UpdatedAtUtc = updatedAtUtc,
                Summaries = new List<LocalizedText> { new LocalizedText("fr", new string('a', 200)) },
            },
            new HistoryEvent
            {
                Id = "item-refurbishment",
                Key = "item-refurbishment",
                EntityType = HistoryEntityType.ParkItem,
                OwnerId = "item-1",
                ParkId = "park-1",
                ParkItemId = "item-1",
                ContextParkId = "park-1",
                Year = 1990,
                EventType = ParkItemHistoryEventType.Refurbishment.ToString(),
                IsVisible = true,
                UpdatedAtUtc = updatedAtUtc,
                Summaries = new List<LocalizedText> { new LocalizedText("fr", new string('b', 200)) },
            },
        };
        Park[] parks = new[]
        {
            new Park { Id = "park-1", Name = "Mirapolis", IsVisible = true, AdminReviewStatus = AdminReviewStatus.Validated },
        };
        ParkItem[] items = new[]
        {
            new ParkItem { Id = "item-1", ParkId = "park-1", Name = "Mira Looping", IsVisible = true, AdminReviewStatus = AdminReviewStatus.Validated },
        };
        Mock<IHistoryEventRepository> historyRepository = new Mock<IHistoryEventRepository>(MockBehavior.Strict);
        Mock<IParkRepository> parkRepository = new Mock<IParkRepository>(MockBehavior.Strict);
        Mock<IParkItemRepository> itemRepository = new Mock<IParkItemRepository>(MockBehavior.Strict);
        historyRepository
            .Setup(repository => repository.GetPublicVisibleEventsAsync(50000, It.IsAny<CancellationToken>()))
            .ReturnsAsync(events);
        itemRepository
            .Setup(repository => repository.GetByIdsAsync(It.Is<IReadOnlyCollection<string>>(ids => ids.SequenceEqual(new[] { "item-1" })), It.IsAny<CancellationToken>()))
            .ReturnsAsync(items);
        parkRepository
            .Setup(repository => repository.GetByIdsAsync(It.Is<IEnumerable<string>>(ids => ids.OrderBy(id => id).SequenceEqual(new[] { "park-1" })), It.IsAny<CancellationToken>()))
            .ReturnsAsync(parks);
        SetupPublicHistorySitemapParks(parkRepository, parks);
        SetupPublicSitemapItems(itemRepository, items);
        HistoryTimelinesSitemapSectionProvider provider = new HistoryTimelinesSitemapSectionProvider(
            historyRepository.Object,
            parkRepository.Object,
            itemRepository.Object);
        SitemapGenerationContext context = new SitemapGenerationContext { SupportedLanguages = new[] { "fr", "en" } };

        IReadOnlyCollection<SitemapUrlEntry> urls = await provider.GetUrlsAsync(context, CancellationToken.None);

        // Substance cumulée FR : 400 caractères >= 300 -> chronologie émise en
        // FR uniquement ; aucun résumé EN -> pas d'URL EN.
        Assert.Single(urls);
        Assert.Contains(urls, static url => url.RelativePath == "/fr/park/park-1/mirapolis/item/item-1/mira-looping/history");
        Assert.DoesNotContain(urls, static url => url.RelativePath.Contains("/en/", StringComparison.OrdinalIgnoreCase));
        historyRepository.VerifyAll();
        parkRepository.VerifyAll();
        itemRepository.VerifyAll();
    }

    [Fact]
    public async Task HistoryArticlesProvider_WhenPublishedArticlesExist_ShouldReturnArticleUrlsOnly()
    {
        DateTime updatedAtUtc = new DateTime(2026, 3, 4, 0, 0, 0, DateTimeKind.Utc);
        HistoryEvent[] events = new[]
        {
            new HistoryEvent
            {
                Id = "park-opening",
                Key = "park-opening",
                EntityType = HistoryEntityType.Park,
                OwnerId = "park-1",
                ParkId = "park-1",
                Year = 1987,
                EventType = ParkHistoryEventType.Opening.ToString(),
                IsVisible = true,
                UpdatedAtUtc = updatedAtUtc,
            },
            new HistoryEvent
            {
                Id = "park-major",
                Key = "park-major",
                EntityType = HistoryEntityType.Park,
                OwnerId = "park-1",
                ParkId = "park-1",
                Year = 1988,
                EventType = ParkHistoryEventType.OperatorChange.ToString(),
                IsMajor = true,
                IsVisible = true,
                Titles = new List<LocalizedText> { new LocalizedText("fr", "Changement d'exploitant") },
                UpdatedAtUtc = updatedAtUtc,
                Article = new HistoryArticle { Slug = "changement-exploitant", IsPublished = true },
            },
            new HistoryEvent
            {
                Id = "item-major",
                Key = "item-major",
                EntityType = HistoryEntityType.ParkItem,
                OwnerId = "item-1",
                ParkId = "park-1",
                ParkItemId = "item-1",
                ContextParkId = "park-1",
                Year = 1987,
                EventType = ParkItemHistoryEventType.Opening.ToString(),
                IsMajor = true,
                IsVisible = true,
                UpdatedAtUtc = updatedAtUtc,
                Article = new HistoryArticle { Slug = "ouverture-mira-looping", IsPublished = true },
            },
        };
        Park[] parks = new[]
        {
            new Park { Id = "park-1", Name = "Mirapolis", IsVisible = true, AdminReviewStatus = AdminReviewStatus.Validated },
        };
        ParkItem[] items = new[]
        {
            new ParkItem { Id = "item-1", ParkId = "park-1", Name = "Mira Looping", IsVisible = true, AdminReviewStatus = AdminReviewStatus.Validated },
        };
        Mock<IHistoryEventRepository> historyRepository = new Mock<IHistoryEventRepository>(MockBehavior.Strict);
        Mock<IParkRepository> parkRepository = new Mock<IParkRepository>(MockBehavior.Strict);
        Mock<IParkItemRepository> itemRepository = new Mock<IParkItemRepository>(MockBehavior.Strict);
        historyRepository
            .Setup(repository => repository.GetPublicSitemapCandidatesAsync(50000, It.IsAny<CancellationToken>()))
            .ReturnsAsync(events);
        itemRepository
            .Setup(repository => repository.GetByIdsAsync(It.Is<IReadOnlyCollection<string>>(ids => ids.SequenceEqual(new[] { "item-1" })), It.IsAny<CancellationToken>()))
            .ReturnsAsync(items);
        parkRepository
            .Setup(repository => repository.GetByIdsAsync(It.Is<IEnumerable<string>>(ids => ids.OrderBy(id => id).SequenceEqual(new[] { "park-1" })), It.IsAny<CancellationToken>()))
            .ReturnsAsync(parks);
        HistoryArticlesSitemapSectionProvider provider = new HistoryArticlesSitemapSectionProvider(
            historyRepository.Object,
            parkRepository.Object,
            itemRepository.Object);
        SitemapGenerationContext context = new SitemapGenerationContext { SupportedLanguages = new[] { "fr" } };

        IReadOnlyCollection<SitemapUrlEntry> urls = await provider.GetUrlsAsync(context, CancellationToken.None);

        Assert.Equal(2, urls.Count);
        Assert.Contains(urls, static url => url.RelativePath == "/fr/park/park-1/mirapolis/history/park-major/changement-exploitant");
        Assert.Contains(urls, static url => url.RelativePath == "/fr/park/park-1/mirapolis/item/item-1/mira-looping/history/item-major/ouverture-mira-looping");
        Assert.DoesNotContain(urls, static url => url.RelativePath == "/fr/park/park-1/mirapolis/history");
        historyRepository.VerifyAll();
        parkRepository.VerifyAll();
        itemRepository.VerifyAll();
    }

    private static Park CreateLocatedPark(string id, string name, DateTime updatedAtUtc)
    {
        Park park = new Park
        {
            Id = id,
            Name = name,
            IsVisible = true,
            AdminReviewStatus = AdminReviewStatus.Validated,
            UpdatedAtUtc = updatedAtUtc,
        };
        park.SetPosition(48.86, 2.35);
        return park;
    }

    private static Mock<IParkWeatherRepository> CreateWeatherRepository(int forecastDayCount)
    {
        Mock<IParkWeatherRepository> weatherRepository = new Mock<IParkWeatherRepository>(MockBehavior.Strict);
        ParkWeatherDailySnapshot? latestSnapshot = forecastDayCount > 0
            ? new ParkWeatherDailySnapshot
            {
                ParkId = "park-1",
                DataKind = ParkWeatherDataKind.Forecast,
                LocalDate = DateOnly.FromDateTime(DateTime.UtcNow),
                FetchedAtUtc = DateTime.UtcNow,
            }
            : null;
        weatherRepository
            .Setup(repository => repository.GetLatestForecastSnapshotAsync(It.IsAny<string>(), It.IsAny<CancellationToken>()))
            .ReturnsAsync(latestSnapshot);
        weatherRepository
            .Setup(repository => repository.GetForecastAsync(It.IsAny<string>(), It.IsAny<DateOnly>(), It.IsAny<int>(), It.IsAny<CancellationToken>()))
            .ReturnsAsync(Enumerable.Range(0, forecastDayCount).Select(static _ => new ParkWeatherDailySnapshot()).ToList());
        return weatherRepository;
    }

    private static void SetupPublicHistorySitemapParks(Mock<IParkRepository> repository, IReadOnlyCollection<Park> parks)
    {
        repository
            .Setup(item => item.GetPageAsync(
                It.IsAny<int>(),
                It.IsAny<int>(),
                false,
                true,
                null,
                null,
                null,
                null,
                ClosedEntityFilter.All,
                It.IsAny<CancellationToken>(),
                ParkAdminSortField.Default,
                false,
                null))
            .Returns((
                int page,
                int pageSize,
                bool includeHidden,
                bool? isVisible,
                AdminReviewStatus? adminReviewStatus,
                ParkType? type,
                string? countryCode,
                bool? hasValidCoordinates,
                ClosedEntityFilter closedFilter,
                CancellationToken cancellationToken,
                ParkAdminSortField sortField,
                bool sortDescending,
                ParkAudienceClassificationFilter? audienceClassificationFilter) =>
            {
                IReadOnlyCollection<Park> pageItems = parks
                    .Skip((page - 1) * pageSize)
                    .Take(pageSize)
                    .ToList();

                return Task.FromResult(new PagedResult<Park>(pageItems, page, pageSize, parks.Count));
            });
    }

    private static void SetupPublicSitemapParks(Mock<IParkRepository> repository, IReadOnlyCollection<Park> parks)
    {
        repository
            .Setup(item => item.GetPageAsync(
                It.IsAny<int>(),
                It.IsAny<int>(),
                false,
                true,
                null,
                null,
                null,
                null,
                ClosedEntityFilter.All,
                It.IsAny<CancellationToken>(),
                ParkAdminSortField.Default,
                false,
                null))
            .Returns((
                int page,
                int pageSize,
                bool includeHidden,
                bool? isVisible,
                AdminReviewStatus? adminReviewStatus,
                ParkType? type,
                string? countryCode,
                bool? hasValidCoordinates,
                ClosedEntityFilter closedFilter,
                CancellationToken cancellationToken,
                ParkAdminSortField sortField,
                bool sortDescending,
                ParkAudienceClassificationFilter? audienceClassificationFilter) =>
            {
                IReadOnlyCollection<Park> pageItems = parks
                    .Skip((page - 1) * pageSize)
                    .Take(pageSize)
                    .ToList();

                return Task.FromResult(new PagedResult<Park>(pageItems, page, pageSize, parks.Count));
            });
    }

    private static void SetupPublicSitemapItems(Mock<IParkItemRepository> repository, IReadOnlyCollection<ParkItem> items)
    {
        repository
            .Setup(item => item.GetPageAsync(
                It.IsAny<int>(),
                It.IsAny<int>(),
                null,
                null,
                false,
                true,
                null,
                null,
                null,
                null,
                null,
                null,
                It.IsAny<CancellationToken>(),
                ParkItemAdminSortField.ParkId,
                false))
            .Returns((
                int page,
                int pageSize,
                string? parkId,
                string? search,
                bool includeHidden,
                bool? isVisible,
                AdminReviewStatus? adminReviewStatus,
                ParkItemCategory? category,
                ParkItemType? type,
                string? zoneId,
                string? manufacturerId,
                ParkItemContentBacklogFilter? contentBacklogFilter,
                CancellationToken cancellationToken,
                ParkItemAdminSortField sortField,
                bool sortDescending) =>
            {
                IReadOnlyCollection<ParkItem> pageItems = items
                    .Skip((page - 1) * pageSize)
                    .Take(pageSize)
                    .ToList();

                return Task.FromResult(new PagedResult<ParkItem>(pageItems, page, pageSize, items.Count));
            });
    }

    private static ParkItem CreateIndexableParkItem(
        string id,
        string parkId,
        string name,
        ParkItemCategory category = ParkItemCategory.Attraction,
        ParkItemType type = ParkItemType.FlatRide)
    {
        return new ParkItem
        {
            Id = id,
            ParkId = parkId,
            Name = name,
            Category = category,
            Type = type,
            IsVisible = true,
            AdminReviewStatus = AdminReviewStatus.Validated,
            Descriptions = new List<LocalizedText>
            {
                new LocalizedText("fr", new string('a', 320)),
                new LocalizedText("en", new string('b', 320)),
            },
            AttractionDetails = new AttractionDetails { HeightInMeters = 10d },
        };
    }

    private static Mock<IImageRepository> CreateImageRepository(params Image[] images)
    {
        Mock<IImageRepository> repository = new Mock<IImageRepository>(MockBehavior.Strict);
        repository
            .Setup(item => item.GetPageAsync(It.IsAny<int>(), It.IsAny<int>(), It.IsAny<ImageSearchCriteria>(), It.IsAny<CancellationToken>()))
            .Returns((int page, int pageSize, ImageSearchCriteria criteria, CancellationToken cancellationToken) =>
            {
                int safePage = Math.Max(1, page);
                int safePageSize = Math.Max(1, pageSize);
                List<Image> matchingImages = images
                    .Where(image => MatchesCriteria(image, criteria))
                    .ToList();
                IReadOnlyCollection<Image> pageItems = matchingImages
                    .Skip((safePage - 1) * safePageSize)
                    .Take(safePageSize)
                    .ToList();

                return Task.FromResult(new PagedResult<Image>(pageItems, safePage, safePageSize, matchingImages.Count));
            });

        return repository;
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
            UpdatedAtUtc = DateTime.UnixEpoch,
        };
    }

    private static Mock<IVideoRepository> CreateVideoRepository(params Video[] videos)
    {
        Mock<IVideoRepository> repository = new Mock<IVideoRepository>(MockBehavior.Strict);
        repository
            .Setup(item => item.GetPageAsync(It.IsAny<int>(), It.IsAny<int>(), It.IsAny<VideoSearchCriteria>(), It.IsAny<CancellationToken>()))
            .Returns((int page, int pageSize, VideoSearchCriteria criteria, CancellationToken cancellationToken) =>
            {
                int safePage = Math.Max(1, page);
                int safePageSize = Math.Max(1, pageSize);
                List<Video> matchingVideos = videos
                    .Where(video => MatchesCriteria(video, criteria))
                    .ToList();
                IReadOnlyCollection<Video> pageItems = matchingVideos
                    .Skip((safePage - 1) * safePageSize)
                    .Take(safePageSize)
                    .ToList();

                return Task.FromResult(new PagedResult<Video>(pageItems, safePage, safePageSize, matchingVideos.Count));
            });

        return repository;
    }

    private static Video CreateVideo(
        string id,
        VideoOwnerType ownerType,
        string ownerId,
        string title,
        DateTime updatedAtUtc,
        bool isPublished = true,
        IReadOnlyCollection<string>? languageCodes = null)
    {
        return new Video
        {
            Id = id,
            OwnerType = ownerType,
            OwnerId = ownerId,
            Title = title,
            IsPublished = isPublished,
            LanguageCodes = languageCodes?.ToList() ?? new List<string>(),
            UpdatedAtUtc = updatedAtUtc,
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

    private static bool MatchesCriteria(Video video, VideoSearchCriteria criteria)
    {
        if (criteria.OwnerType.HasValue && video.OwnerType != criteria.OwnerType.Value)
        {
            return false;
        }

        if (!string.IsNullOrWhiteSpace(criteria.OwnerId) && !string.Equals(video.OwnerId, criteria.OwnerId.Trim(), StringComparison.OrdinalIgnoreCase))
        {
            return false;
        }

        if (criteria.IsPublished.HasValue && video.IsPublished != criteria.IsPublished.Value)
        {
            return false;
        }

        return true;
    }
}
