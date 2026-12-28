using AmusementPark.Application.Abstractions;
using AmusementPark.Application.Errors;
using AmusementPark.Application.Features.News.Ports;
using AmusementPark.Application.Features.News.Queries;
using AmusementPark.Application.Features.News.Results;
using AmusementPark.Application.Features.News.Services;
using AmusementPark.Core.Domain.News;

namespace AmusementPark.Application.Features.News.Handlers;

public sealed class GetNewsArticleBySlugQueryHandler : IQueryHandler<GetNewsArticleBySlugQuery, ApplicationResult<NewsArticleResult>>
{
    private readonly INewsArticleRepository newsArticleRepository;
    private readonly NewsArticleHydration hydration;

    public GetNewsArticleBySlugQueryHandler(INewsArticleRepository newsArticleRepository, NewsArticleHydration hydration)
    {
        this.newsArticleRepository = newsArticleRepository;
        this.hydration = hydration;
    }

    public async Task<ApplicationResult<NewsArticleResult>> HandleAsync(GetNewsArticleBySlugQuery query, CancellationToken cancellationToken = default)
    {
        if (string.IsNullOrWhiteSpace(query.Slug))
        {
            return ApplicationResult<NewsArticleResult>.Failure(ApplicationErrors.Required("slug"));
        }

        NewsArticle? article = query.IncludeUnpublished
            ? await this.newsArticleRepository.GetBySlugAsync(query.Slug.Trim(), cancellationToken)
            : await this.newsArticleRepository.GetPublishedBySlugAsync(query.Slug.Trim(), cancellationToken);

        if (article is null)
        {
            return ApplicationResult<NewsArticleResult>.Failure(NewsApplicationErrors.ArticleNotFound());
        }

        IReadOnlyCollection<NewsArticleResult> hydrated = await this.hydration.HydrateAsync(new[] { article }, cancellationToken);
        return ApplicationResult<NewsArticleResult>.Success(hydrated.Single());
    }
}
