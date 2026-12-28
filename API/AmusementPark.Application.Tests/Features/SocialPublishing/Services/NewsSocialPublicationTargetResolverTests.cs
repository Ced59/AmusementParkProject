using AmusementPark.Application.Features.SocialPublishing.Contracts;
using AmusementPark.Application.Tests.Features.News;
using AmusementPark.Application.Features.SocialPublishing.Services;
using AmusementPark.Core.Domain.News;
using Xunit;

namespace AmusementPark.Application.Tests.Features.SocialPublishing.Services;

public sealed class NewsSocialPublicationTargetResolverTests
{
    [Fact]
    public async Task ResolveAsync_PublishedNewsArticle_ReturnsNewsTargetWithHeroImage()
    {
        AmusementPark.Core.Domain.News.NewsArticle article = Features.News.NewsArticleTestData.CreateCompleteArticle(
            "1",
            "grande-motte-accident",
            NewsArticleStatus.Published,
            DateTime.UtcNow.AddHours(-1));
        article.HeroImageId = "image-1";
        FakeNewsArticleRepository repository = new FakeNewsArticleRepository(article);
        NewsSocialPublicationTargetResolver resolver = new NewsSocialPublicationTargetResolver(repository);

        ResolvedSocialPublicationTarget? target = await resolver.ResolveAsync(
            new Uri("https://amusement-parks.fun/fr/actualites/grande-motte-accident"),
            new[] { "fr", "actualites", "grande-motte-accident" },
            CancellationToken.None);

        Assert.NotNull(target);
        Assert.Equal(SocialPublicationTargetKind.NewsArticle, target.Kind);
        Assert.Equal("image-1", target.DirectImageId);
        Assert.Equal("Title fr", target.FrenchName);
    }

    [Fact]
    public async Task ResolveAsync_DraftNewsArticle_ReturnsNull()
    {
        AmusementPark.Core.Domain.News.NewsArticle article = Features.News.NewsArticleTestData.CreateCompleteArticle(
            "1",
            "draft-article",
            NewsArticleStatus.Draft);
        FakeNewsArticleRepository repository = new FakeNewsArticleRepository(article);
        NewsSocialPublicationTargetResolver resolver = new NewsSocialPublicationTargetResolver(repository);

        ResolvedSocialPublicationTarget? target = await resolver.ResolveAsync(
            new Uri("https://amusement-parks.fun/fr/actualites/draft-article"),
            new[] { "fr", "actualites", "draft-article" },
            CancellationToken.None);

        Assert.Null(target);
    }

    [Fact]
    public async Task ResolveAsync_SlugOfAnotherLanguage_ReturnsNull()
    {
        AmusementPark.Core.Domain.News.NewsArticle article = Features.News.NewsArticleTestData.CreateCompleteArticle(
            "1",
            "shared-slug",
            NewsArticleStatus.Published,
            DateTime.UtcNow.AddHours(-1));
        article.Slugs.RemoveAll(text => text.LanguageCode == "en");
        article.Slugs.Add(new AmusementPark.Core.Localization.LocalizedText("en", "english-slug"));
        FakeNewsArticleRepository repository = new FakeNewsArticleRepository(article);
        NewsSocialPublicationTargetResolver resolver = new NewsSocialPublicationTargetResolver(repository);

        ResolvedSocialPublicationTarget? target = await resolver.ResolveAsync(
            new Uri("https://amusement-parks.fun/en/actualites/shared-slug"),
            new[] { "en", "actualites", "shared-slug" },
            CancellationToken.None);

        Assert.Null(target);
    }
}
