using AmusementPark.Application.Features.News.Services;
using AmusementPark.Core.Domain.News;
using Xunit;

namespace AmusementPark.Application.Tests.Features.News.Services;

public sealed class NewsFeedXmlBuilderTests
{
    [Fact]
    public void BuildRss_IncludesPublishedArticleForTheLanguage()
    {
        NewsArticle article = NewsArticleTestData.CreateCompleteArticle("1", "grande-motte", NewsArticleStatus.Published, new DateTime(2026, 12, 28, 7, 0, 0, DateTimeKind.Utc));

        NewsFeedXmlBuilder builder = new NewsFeedXmlBuilder();
        string xml = builder.BuildRss(new[] { article }, "fr", "https://amusement-parks.fun", "Amusement Parks Fun", "Actualités");

        Assert.Contains("<rss version=\"2.0\">", xml);
        Assert.Contains("https://amusement-parks.fun/fr/actualites/grande-motte", xml);
        Assert.Contains("Title fr", xml);
    }

    [Fact]
    public void BuildRss_SkipsArticlesWithoutSlugInTheLanguage()
    {
        NewsArticle article = NewsArticleTestData.CreateCompleteArticle("1", "only-slug", NewsArticleStatus.Published, DateTime.UtcNow);
        article.Slugs.RemoveAll(text => text.LanguageCode == "fr");

        NewsFeedXmlBuilder builder = new NewsFeedXmlBuilder();
        string xml = builder.BuildRss(new[] { article }, "fr", "https://amusement-parks.fun", "Amusement Parks Fun", "Actualités");

        Assert.DoesNotContain("<item>", xml);
    }
}
