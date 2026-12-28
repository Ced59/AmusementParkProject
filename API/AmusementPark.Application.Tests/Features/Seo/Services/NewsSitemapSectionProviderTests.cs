using AmusementPark.Application.Features.Seo.Models;
using AmusementPark.Application.Features.Seo.Services;
using AmusementPark.Application.Tests.Features.News;
using AmusementPark.Core.Domain.News;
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

    private static SitemapGenerationContext CreateContext()
    {
        return new SitemapGenerationContext
        {
            SupportedLanguages = Languages,
        };
    }
}
