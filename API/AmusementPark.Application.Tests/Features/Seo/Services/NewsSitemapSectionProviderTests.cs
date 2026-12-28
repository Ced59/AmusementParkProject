using AmusementPark.Application.Common.Results;
using AmusementPark.Application.Features.Seo.Handlers;
using AmusementPark.Application.Features.Seo.Models;
using AmusementPark.Application.Features.Seo.Ports;
using AmusementPark.Application.Features.Seo.Queries;
using AmusementPark.Application.Features.Seo.Results;
using AmusementPark.Application.Features.Seo.Services;
using AmusementPark.Application.Tests.Features.News;
using AmusementPark.Core.Domain.News;
using Moq;
using Xunit;

namespace AmusementPark.Application.Tests.Features.Seo.Services;

public sealed class NewsSitemapSectionProviderTests
{
    private static readonly string[] Languages = { "en", "fr" };

    [Fact]
    public async Task NewsSitemap_OnlyIncludesArticlesPublishedWithin48Hours_WithNewsMetadata()
    {
        FakeNewsArticleRepository repository = new FakeNewsArticleRepository(
            NewsArticleTestData.CreateCompleteArticle("1", "recent", NewsArticleStatus.Published, DateTime.UtcNow.AddHours(-5)),
            NewsArticleTestData.CreateCompleteArticle("2", "old", NewsArticleStatus.Published, DateTime.UtcNow.AddDays(-4)));

        NewsSitemapSectionProvider provider = new NewsSitemapSectionProvider(repository);
        IReadOnlyCollection<SitemapUrlEntry> urls = await provider.GetUrlsAsync(CreateContext(), CancellationToken.None);

        Assert.Equal(2, urls.Count);
        Assert.All(urls, url => Assert.NotNull(url.News));
        Assert.Contains(urls, url => url.RelativePath == "/fr/actualites/recent");
        Assert.DoesNotContain(urls, url => url.RelativePath.Contains("old"));
    }

    [Fact]
    public async Task Archive_IncludesOldArticles_WithoutNewsMetadata()
    {
        FakeNewsArticleRepository repository = new FakeNewsArticleRepository(
            NewsArticleTestData.CreateCompleteArticle("1", "recent", NewsArticleStatus.Published, DateTime.UtcNow.AddHours(-5)),
            NewsArticleTestData.CreateCompleteArticle("2", "old", NewsArticleStatus.Published, DateTime.UtcNow.AddDays(-4)));

        NewsArticlesSitemapSectionProvider provider = new NewsArticlesSitemapSectionProvider(repository);
        IReadOnlyCollection<SitemapUrlEntry> urls = await provider.GetUrlsAsync(CreateContext(), CancellationToken.None);

        Assert.Equal(4, urls.Count);
        Assert.All(urls, url => Assert.Null(url.News));
    }

    [Fact]
    public async Task NewsProviders_NeverEmitHistoryArticleUrls()
    {
        // Règle SEO permanente : les articles d'histoire gardent leur URL
        // canonique unique sous /history ; les sections news ne doivent
        // émettre que des URL /actualites de NewsArticle autonomes.
        FakeNewsArticleRepository repository = new FakeNewsArticleRepository(
            NewsArticleTestData.CreateCompleteArticle("1", "recent", NewsArticleStatus.Published, DateTime.UtcNow.AddHours(-5)),
            NewsArticleTestData.CreateCompleteArticle("2", "old", NewsArticleStatus.Published, DateTime.UtcNow.AddDays(-4)));

        NewsSitemapSectionProvider newsProvider = new NewsSitemapSectionProvider(repository);
        NewsArticlesSitemapSectionProvider archiveProvider = new NewsArticlesSitemapSectionProvider(repository);
        IReadOnlyCollection<SitemapUrlEntry> newsUrls = await newsProvider.GetUrlsAsync(CreateContext(), CancellationToken.None);
        IReadOnlyCollection<SitemapUrlEntry> archiveUrls = await archiveProvider.GetUrlsAsync(CreateContext(), CancellationToken.None);

        Assert.All(
            newsUrls.Concat(archiveUrls),
            url =>
            {
                Assert.Contains("/actualites/", url.RelativePath);
                Assert.DoesNotContain("/history", url.RelativePath);
            });
    }

    [Fact]
    public void SitemapXmlWriter_EmitsNewsExtension_WhenEntryCarriesNewsMetadata()
    {
        SitemapUrlEntry entry = new SitemapUrlEntry("/fr/actualites/recent", DateTime.UtcNow, "monthly", 0.6m)
        {
            News = new SitemapNewsEntry("Amusement Parks Fun", "fr", new DateTime(2026, 12, 28, 7, 0, 0, DateTimeKind.Utc), "Titre"),
        };

        SitemapXmlWriter writer = new SitemapXmlWriter();
        string xml = writer.WriteUrlSet("https://amusement-parks.fun", new[] { entry });

        Assert.Contains("xmlns:news=\"http://www.google.com/schemas/sitemap-news/0.9\"", xml);
        Assert.Contains("<news:name>Amusement Parks Fun</news:name>", xml);
        Assert.Contains("<news:language>fr</news:language>", xml);
        Assert.Contains("<news:title>Titre</news:title>", xml);
    }

    [Fact]
    public void NewsProviders_KeyStemMatchesFileNameStem()
    {
        // Le handler public résout une section par le nom de fichier
        // demandé, comparé aux clés de section du snapshot : la clé et
        // le nom de fichier doivent partager la même base, comme pour
        // tous les autres providers. L'inversion historique
        // (clé « news-sitemap », fichier « sitemap-news.xml ») rendait
        // la section 48 h introuvable sous son nom public et faisait
        // échouer la republication du snapshot statique SEO.
        FakeNewsArticleRepository repository = new FakeNewsArticleRepository();

        NewsSitemapSectionProvider newsProvider = new NewsSitemapSectionProvider(repository);
        NewsArticlesSitemapSectionProvider archiveProvider = new NewsArticlesSitemapSectionProvider(repository);

        Assert.Equal("sitemap-news", newsProvider.Key);
        Assert.Equal("sitemap-news.xml", newsProvider.FileName);
        Assert.Equal("news-articles", archiveProvider.Key);
        Assert.Equal("news-articles.xml", archiveProvider.FileName);
    }

    [Fact]
    public async Task GeneratedNewsSitemapSection_IsResolvableByItsPublicFileName()
    {
        FakeNewsArticleRepository repository = new FakeNewsArticleRepository(
            NewsArticleTestData.CreateCompleteArticle("1", "recent", NewsArticleStatus.Published, DateTime.UtcNow.AddHours(-5)));

        SitemapSnapshot? savedSnapshot = null;
        Mock<ISeoSitemapSnapshotRepository> snapshotRepository = new Mock<ISeoSitemapSnapshotRepository>(MockBehavior.Strict);
        Mock<ISeoSitemapGenerationHistoryRepository> historyRepository = new Mock<ISeoSitemapGenerationHistoryRepository>(MockBehavior.Strict);
        snapshotRepository
            .Setup(repository => repository.SaveAsync(It.IsAny<SitemapSnapshot>(), It.IsAny<CancellationToken>()))
            .Callback<SitemapSnapshot, CancellationToken>((snapshot, _) => savedSnapshot = snapshot)
            .Returns(Task.CompletedTask);
        historyRepository
            .Setup(repository => repository.WriteAsync(It.IsAny<SitemapGenerationHistoryEntry>(), It.IsAny<CancellationToken>()))
            .Returns(Task.CompletedTask);

        SeoSitemapGenerationOrchestrator orchestrator = new SeoSitemapGenerationOrchestrator(
            new ISitemapSectionProvider[] { new NewsSitemapSectionProvider(repository) },
            new SitemapXmlWriter(),
            snapshotRepository.Object,
            historyRepository.Object,
            new InMemorySeoSitemapRuntimeStateStore());

        SitemapGenerationResult generationResult = await orchestrator.GenerateAsync(
            "https://amusement-parks.fun",
            CreateContext(),
            SitemapGenerationTrigger.Manual,
            triggeredByUserId: null,
            triggeredByUserEmail: null,
            CancellationToken.None);

        Assert.Equal(SitemapGenerationStatus.Succeeded, generationResult.Status);
        Assert.NotNull(savedSnapshot);
        SitemapSnapshot snapshot = savedSnapshot!;
        Assert.Contains(snapshot.Sections, static section => section.Key == "sitemap-news-fr" && section.FileName == "sitemap-news-fr.xml");
        Assert.Contains("https://amusement-parks.fun/sitemap-news-fr.xml", snapshot.IndexXml, StringComparison.Ordinal);
        Assert.True(snapshot.SectionXmlByKey.ContainsKey("sitemap-news-fr"));

        snapshotRepository
            .Setup(repository => repository.GetLatestAsync(It.IsAny<CancellationToken>()))
            .ReturnsAsync(snapshot);
        snapshotRepository
            .Setup(repository => repository.GetSectionXmlAsync("sitemap-news-fr", It.IsAny<CancellationToken>()))
            .Returns(() => Task.FromResult<string?>(snapshot.SectionXmlByKey["sitemap-news-fr"]));

        GetPublicSitemapDocumentQueryHandler handler = new GetPublicSitemapDocumentQueryHandler(
            snapshotRepository.Object,
            orchestrator,
            new SitemapXmlWriter());

        ApplicationResult<SitemapDocumentResult> result = await handler.HandleAsync(
            new GetPublicSitemapDocumentQuery("sitemap-news-fr.xml", "https://amusement-parks.fun", Languages),
            CancellationToken.None);

        Assert.True(result.IsSuccess);
        Assert.NotNull(result.Value);
        Assert.Contains("/fr/actualites/recent", result.Value!.Content, StringComparison.Ordinal);
        Assert.Contains("<news:news>", result.Value.Content, StringComparison.Ordinal);
    }

    private static SitemapGenerationContext CreateContext()
    {
        return new SitemapGenerationContext
        {
            SupportedLanguages = Languages,
        };
    }
}
