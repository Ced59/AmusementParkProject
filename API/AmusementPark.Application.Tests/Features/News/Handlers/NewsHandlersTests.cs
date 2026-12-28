using AmusementPark.Application.Common.Results;
using AmusementPark.Application.Errors;
using AmusementPark.Application.Features.Images.Ports;
using AmusementPark.Application.Features.News.Commands;
using AmusementPark.Application.Features.News.Handlers;
using AmusementPark.Application.Features.News.Queries;
using AmusementPark.Application.Features.News.Results;
using AmusementPark.Application.Features.News.Services;
using AmusementPark.Application.Features.ParkItems.Ports;
using AmusementPark.Application.Features.Parks.Ports;
using AmusementPark.Core.Domain.Images;
using AmusementPark.Core.Domain.News;
using AmusementPark.Core.Domain.Parks;
using Moq;
using Xunit;

namespace AmusementPark.Application.Tests.Features.News.Handlers;

public sealed class NewsHandlersTests
{
    [Fact]
    public async Task GetPublishedPage_ReturnsOnlyPublishedArticles()
    {
        FakeNewsArticleRepository repository = new FakeNewsArticleRepository(
            NewsArticleTestData.CreateCompleteArticle("1", "published-one", NewsArticleStatus.Published, DateTime.UtcNow.AddHours(-2)),
            NewsArticleTestData.CreateCompleteArticle("2", "draft-one", NewsArticleStatus.Draft));

        GetNewsArticlesPageQueryHandler handler = new GetNewsArticlesPageQueryHandler(repository, CreateHydration());
        ApplicationResult<PagedResult<NewsArticleResult>> result = await handler.HandleAsync(
            new GetNewsArticlesPageQuery(1, 10, null, null),
            CancellationToken.None);

        Assert.True(result.IsSuccess);
        Assert.NotNull(result.Value);
        Assert.Equal(1L, result.Value.TotalItems);
        Assert.Equal("published-one", result.Value.Items.Single().Article.Slugs[0].Value);
    }

    [Fact]
    public async Task GetPublishedPage_FiltersByLinkedPark()
    {
        NewsArticle linked = NewsArticleTestData.CreateCompleteArticle("1", "linked", NewsArticleStatus.Published, DateTime.UtcNow.AddHours(-1));
        linked.LinkedParkIds.Add("park-1");
        NewsArticle unlinked = NewsArticleTestData.CreateCompleteArticle("2", "unlinked", NewsArticleStatus.Published, DateTime.UtcNow.AddHours(-1));
        FakeNewsArticleRepository repository = new FakeNewsArticleRepository(linked, unlinked);

        GetNewsArticlesPageQueryHandler handler = new GetNewsArticlesPageQueryHandler(repository, CreateHydration());
        ApplicationResult<PagedResult<NewsArticleResult>> result = await handler.HandleAsync(
            new GetNewsArticlesPageQuery(1, 10, null, "park-1"),
            CancellationToken.None);

        Assert.True(result.IsSuccess);
        Assert.NotNull(result.Value);
        Assert.Equal("linked", result.Value.Items.Single().Article.Slugs[0].Value);
    }

    [Fact]
    public async Task GetBySlug_DraftIsNotPubliclyVisible()
    {
        FakeNewsArticleRepository repository = new FakeNewsArticleRepository(
            NewsArticleTestData.CreateCompleteArticle("1", "draft-slug", NewsArticleStatus.Draft));

        GetNewsArticleBySlugQueryHandler handler = new GetNewsArticleBySlugQueryHandler(repository, CreateHydration());
        ApplicationResult<NewsArticleResult> publicResult = await handler.HandleAsync(
            new GetNewsArticleBySlugQuery("draft-slug", false),
            CancellationToken.None);
        ApplicationResult<NewsArticleResult> previewResult = await handler.HandleAsync(
            new GetNewsArticleBySlugQuery("draft-slug", true),
            CancellationToken.None);

        Assert.False(publicResult.IsSuccess);
        Assert.True(previewResult.IsSuccess);
    }

    [Fact]
    public async Task GetLatest_ClampsLimitAndReturnsPublishedOnly()
    {
        FakeNewsArticleRepository repository = new FakeNewsArticleRepository(
            NewsArticleTestData.CreateCompleteArticle("1", "a", NewsArticleStatus.Published, DateTime.UtcNow.AddHours(-3)),
            NewsArticleTestData.CreateCompleteArticle("2", "b", NewsArticleStatus.Published, DateTime.UtcNow.AddHours(-1)),
            NewsArticleTestData.CreateCompleteArticle("3", "c", NewsArticleStatus.Retracted, DateTime.UtcNow.AddHours(-1)));

        GetLatestNewsArticlesQueryHandler handler = new GetLatestNewsArticlesQueryHandler(repository, CreateHydration());
        ApplicationResult<IReadOnlyCollection<NewsArticleResult>> result = await handler.HandleAsync(
            new GetLatestNewsArticlesQuery(50),
            CancellationToken.None);

        Assert.True(result.IsSuccess);
        Assert.NotNull(result.Value);
        Assert.Equal(2, result.Value.Count);
        Assert.Equal("b", result.Value.First().Article.Slugs[0].Value);
    }

    [Fact]
    public async Task Publish_CompleteDraft_SetsPublishedStatusAndDate()
    {
        FakeNewsArticleRepository repository = new FakeNewsArticleRepository(
            NewsArticleTestData.CreateCompleteArticle("1", "to-publish", NewsArticleStatus.Draft));

        PublishNewsArticleCommandHandler handler = new PublishNewsArticleCommandHandler(repository, new NewsArticlePublicationValidator(), CreateHydration());
        ApplicationResult<NewsArticleResult> result = await handler.HandleAsync(new PublishNewsArticleCommand("1"), CancellationToken.None);

        Assert.True(result.IsSuccess);
        Assert.NotNull(result.Value);
        Assert.Equal(NewsArticleStatus.Published, result.Value.Article.Status);
        Assert.NotNull(result.Value.Article.PublishedAtUtc);
    }

    [Fact]
    public async Task Publish_IncompleteDraft_IsRejected()
    {
        NewsArticle incomplete = NewsArticleTestData.CreateCompleteArticle("1", "incomplete", NewsArticleStatus.Draft);
        incomplete.Titles.RemoveAll(text => text.LanguageCode == "pt");
        incomplete.Sources.Clear();
        FakeNewsArticleRepository repository = new FakeNewsArticleRepository(incomplete);

        PublishNewsArticleCommandHandler handler = new PublishNewsArticleCommandHandler(repository, new NewsArticlePublicationValidator(), CreateHydration());
        ApplicationResult<NewsArticleResult> result = await handler.HandleAsync(new PublishNewsArticleCommand("1"), CancellationToken.None);

        Assert.False(result.IsSuccess);
        Assert.Contains(result.Errors, error => error.Code == "news.publication.invalid");
    }

    [Fact]
    public async Task Retract_PublishedArticle_RemovesItFromPublicQueries()
    {
        FakeNewsArticleRepository repository = new FakeNewsArticleRepository(
            NewsArticleTestData.CreateCompleteArticle("1", "to-retract", NewsArticleStatus.Published, DateTime.UtcNow.AddHours(-1)));

        RetractNewsArticleCommandHandler handler = new RetractNewsArticleCommandHandler(repository, CreateHydration());
        ApplicationResult<NewsArticleResult> result = await handler.HandleAsync(new RetractNewsArticleCommand("1"), CancellationToken.None);

        Assert.True(result.IsSuccess);
        Assert.NotNull(result.Value);
        Assert.Equal(NewsArticleStatus.Retracted, result.Value.Article.Status);

        GetNewsArticleBySlugQueryHandler slugHandler = new GetNewsArticleBySlugQueryHandler(repository, CreateHydration());
        ApplicationResult<NewsArticleResult> publicResult = await slugHandler.HandleAsync(
            new GetNewsArticleBySlugQuery("to-retract", false),
            CancellationToken.None);
        Assert.False(publicResult.IsSuccess);
    }

    [Fact]
    public async Task Upsert_DuplicateSlug_IsRejected()
    {
        FakeNewsArticleRepository repository = new FakeNewsArticleRepository(
            NewsArticleTestData.CreateCompleteArticle("1", "existing-slug", NewsArticleStatus.Draft));
        NewsArticle intruder = NewsArticleTestData.CreateCompleteArticle("2", "existing-slug", NewsArticleStatus.Draft);

        UpsertNewsArticleCommandHandler handler = new UpsertNewsArticleCommandHandler(repository, CreateHydration());
        ApplicationResult<NewsArticleResult> result = await handler.HandleAsync(new UpsertNewsArticleCommand(intruder), CancellationToken.None);

        Assert.False(result.IsSuccess);
        Assert.Contains(result.Errors, error => error.Code == "news.slug.conflict");
    }

    [Fact]
    public async Task Upsert_PublishedArticle_WithIncompleteReplacement_IsRejected()
    {
        FakeNewsArticleRepository repository = new FakeNewsArticleRepository(
            NewsArticleTestData.CreateCompleteArticle("1", "published-slug", NewsArticleStatus.Published, DateTime.UtcNow.AddHours(-2)));
        NewsArticle replacement = NewsArticleTestData.CreateCompleteArticle("1", "published-slug", NewsArticleStatus.Published, DateTime.UtcNow.AddHours(-2));
        replacement.Sources.Clear();
        replacement.AuthorName = string.Empty;

        UpsertNewsArticleCommandHandler handler = new UpsertNewsArticleCommandHandler(repository, CreateHydration());
        ApplicationResult<NewsArticleResult> result = await handler.HandleAsync(new UpsertNewsArticleCommand(replacement), CancellationToken.None);

        Assert.False(result.IsSuccess);
        Assert.Contains(result.Errors, error => error.Code == "news.publication.invalid");
    }

    [Fact]
    public async Task Upsert_NewArticle_IsForcedToDraft()
    {
        FakeNewsArticleRepository repository = new FakeNewsArticleRepository();
        NewsArticle article = NewsArticleTestData.CreateCompleteArticle(string.Empty, "fresh", NewsArticleStatus.Published, DateTime.UtcNow);

        UpsertNewsArticleCommandHandler handler = new UpsertNewsArticleCommandHandler(repository, CreateHydration());
        ApplicationResult<NewsArticleResult> result = await handler.HandleAsync(new UpsertNewsArticleCommand(article), CancellationToken.None);

        Assert.True(result.IsSuccess);
        Assert.NotNull(result.Value);
        Assert.Equal(NewsArticleStatus.Draft, result.Value.Article.Status);
        Assert.Null(result.Value.Article.PublishedAtUtc);
    }

    private static NewsArticleHydration CreateHydration()
    {
        Mock<IParkRepository> parkRepository = new Mock<IParkRepository>();
        parkRepository
            .Setup(repository => repository.GetByIdsAsync(It.IsAny<IEnumerable<string>>(), It.IsAny<CancellationToken>()))
            .ReturnsAsync(Array.Empty<Park>());
        Mock<IParkItemRepository> parkItemRepository = new Mock<IParkItemRepository>();
        parkItemRepository
            .Setup(repository => repository.GetByIdsAsync(It.IsAny<IReadOnlyCollection<string>>(), It.IsAny<CancellationToken>()))
            .ReturnsAsync(Array.Empty<ParkItem>());
        Mock<IImageRepository> imageRepository = new Mock<IImageRepository>();
        imageRepository
            .Setup(repository => repository.GetByIdsAsync(It.IsAny<IReadOnlyCollection<string>>(), It.IsAny<CancellationToken>()))
            .ReturnsAsync(Array.Empty<Image>());
        return new NewsArticleHydration(parkRepository.Object, parkItemRepository.Object, imageRepository.Object);
    }
}
