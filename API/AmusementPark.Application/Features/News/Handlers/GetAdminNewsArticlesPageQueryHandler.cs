using AmusementPark.Application.Abstractions;
using AmusementPark.Application.Common.Results;
using AmusementPark.Application.Errors;
using AmusementPark.Application.Features.News.Ports;
using AmusementPark.Application.Features.News.Queries;
using AmusementPark.Application.Features.News.Results;
using AmusementPark.Application.Features.News.Services;
using AmusementPark.Core.Domain.News;

namespace AmusementPark.Application.Features.News.Handlers;

public sealed class GetAdminNewsArticlesPageQueryHandler : IQueryHandler<GetAdminNewsArticlesPageQuery, ApplicationResult<PagedResult<NewsArticleResult>>>
{
    private readonly INewsArticleRepository newsArticleRepository;
    private readonly NewsArticleHydration hydration;

    public GetAdminNewsArticlesPageQueryHandler(INewsArticleRepository newsArticleRepository, NewsArticleHydration hydration)
    {
        this.newsArticleRepository = newsArticleRepository;
        this.hydration = hydration;
    }

    public async Task<ApplicationResult<PagedResult<NewsArticleResult>>> HandleAsync(GetAdminNewsArticlesPageQuery query, CancellationToken cancellationToken = default)
    {
        int page = Math.Max(1, query.Page);
        int pageSize = Math.Clamp(query.PageSize, 1, 100);

        PagedResult<NewsArticle> articlesPage = await this.newsArticleRepository.GetAdminPageAsync(
            page,
            pageSize,
            query.Status,
            string.IsNullOrWhiteSpace(query.Search) ? null : query.Search.Trim(),
            cancellationToken);

        IReadOnlyCollection<NewsArticleResult> hydrated = await this.hydration.HydrateAsync(articlesPage.Items, cancellationToken);
        PagedResult<NewsArticleResult> result = new PagedResult<NewsArticleResult>(hydrated, articlesPage.Page, articlesPage.PageSize, articlesPage.TotalItems);
        return ApplicationResult<PagedResult<NewsArticleResult>>.Success(result);
    }
}
