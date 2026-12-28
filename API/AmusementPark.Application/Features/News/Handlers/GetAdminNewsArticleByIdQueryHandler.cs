using AmusementPark.Application.Abstractions;
using AmusementPark.Application.Errors;
using AmusementPark.Application.Features.News.Ports;
using AmusementPark.Application.Features.News.Queries;
using AmusementPark.Application.Features.News.Results;
using AmusementPark.Application.Features.News.Services;
using AmusementPark.Core.Domain.News;

namespace AmusementPark.Application.Features.News.Handlers;

public sealed class GetAdminNewsArticleByIdQueryHandler : IQueryHandler<GetAdminNewsArticleByIdQuery, ApplicationResult<NewsArticleResult>>
{
    private readonly INewsArticleRepository newsArticleRepository;
    private readonly NewsArticleHydration hydration;

    public GetAdminNewsArticleByIdQueryHandler(INewsArticleRepository newsArticleRepository, NewsArticleHydration hydration)
    {
        this.newsArticleRepository = newsArticleRepository;
        this.hydration = hydration;
    }

    public async Task<ApplicationResult<NewsArticleResult>> HandleAsync(GetAdminNewsArticleByIdQuery query, CancellationToken cancellationToken = default)
    {
        if (string.IsNullOrWhiteSpace(query.ArticleId))
        {
            return ApplicationResult<NewsArticleResult>.Failure(ApplicationErrors.Required("articleId"));
        }

        NewsArticle? article = await this.newsArticleRepository.GetByIdAsync(query.ArticleId.Trim(), cancellationToken);
        if (article is null)
        {
            return ApplicationResult<NewsArticleResult>.Failure(NewsApplicationErrors.ArticleIdNotFound());
        }

        IReadOnlyCollection<NewsArticleResult> hydrated = await this.hydration.HydrateAsync(new[] { article }, cancellationToken);
        return ApplicationResult<NewsArticleResult>.Success(hydrated.Single());
    }
}
