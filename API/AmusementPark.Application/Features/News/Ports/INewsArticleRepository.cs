using AmusementPark.Application.Common.Results;
using AmusementPark.Core.Domain.News;

namespace AmusementPark.Application.Features.News.Ports;

public interface INewsArticleRepository
{
    Task<NewsArticle?> GetByIdAsync(string articleId, CancellationToken cancellationToken);

    Task<NewsArticle?> GetPublishedBySlugAsync(string slug, CancellationToken cancellationToken);

    Task<NewsArticle?> GetBySlugAsync(string slug, CancellationToken cancellationToken);

    Task<PagedResult<NewsArticle>> GetPublishedPageAsync(
        int page,
        int pageSize,
        NewsArticleCategory? category,
        string? linkedParkId,
        CancellationToken cancellationToken);

    Task<IReadOnlyCollection<NewsArticle>> GetLatestPublishedAsync(int limit, CancellationToken cancellationToken);

    Task<IReadOnlyCollection<NewsArticle>> GetPublishedSinceAsync(DateTime sinceUtc, int limit, CancellationToken cancellationToken);

    Task<IReadOnlyCollection<NewsArticle>> GetAllPublishedAsync(int limit, CancellationToken cancellationToken);

    Task<PagedResult<NewsArticle>> GetAdminPageAsync(int page, int pageSize, NewsArticleStatus? status, string? search, CancellationToken cancellationToken);

    Task<NewsArticle> CreateAsync(NewsArticle article, CancellationToken cancellationToken);

    Task<NewsArticle?> UpdateAsync(NewsArticle article, CancellationToken cancellationToken);

    Task<bool> DeleteAsync(string articleId, CancellationToken cancellationToken);
}
