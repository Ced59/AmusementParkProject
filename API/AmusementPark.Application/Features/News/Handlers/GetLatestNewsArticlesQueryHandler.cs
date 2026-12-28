using AmusementPark.Application.Abstractions;
using AmusementPark.Application.Errors;
using AmusementPark.Application.Features.News.Ports;
using AmusementPark.Application.Features.News.Queries;
using AmusementPark.Application.Features.News.Results;
using AmusementPark.Application.Features.News.Services;
using AmusementPark.Core.Domain.News;

namespace AmusementPark.Application.Features.News.Handlers;

public sealed class GetLatestNewsArticlesQueryHandler : IQueryHandler<GetLatestNewsArticlesQuery, ApplicationResult<IReadOnlyCollection<NewsArticleResult>>>
{
    private readonly INewsArticleRepository newsArticleRepository;
    private readonly NewsArticleHydration hydration;

    public GetLatestNewsArticlesQueryHandler(INewsArticleRepository newsArticleRepository, NewsArticleHydration hydration)
    {
        this.newsArticleRepository = newsArticleRepository;
        this.hydration = hydration;
    }

    public async Task<ApplicationResult<IReadOnlyCollection<NewsArticleResult>>> HandleAsync(GetLatestNewsArticlesQuery query, CancellationToken cancellationToken = default)
    {
        int limit = Math.Clamp(query.Limit, 1, 10);

        IReadOnlyCollection<NewsArticle> articles = await this.newsArticleRepository.GetLatestPublishedAsync(limit, cancellationToken);
        IReadOnlyCollection<NewsArticleResult> hydrated = await this.hydration.HydrateAsync(articles, cancellationToken);
        return ApplicationResult<IReadOnlyCollection<NewsArticleResult>>.Success(hydrated);
    }
}
