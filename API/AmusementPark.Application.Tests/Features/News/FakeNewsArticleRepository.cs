using AmusementPark.Application.Common.Results;
using AmusementPark.Application.Features.News.Ports;
using AmusementPark.Core.Domain.News;

namespace AmusementPark.Application.Tests.Features.News;

/// <summary>
/// Dépôt d'articles d'actualité en mémoire pour les tests des handlers.
/// </summary>
public sealed class FakeNewsArticleRepository : INewsArticleRepository
{
    private readonly List<NewsArticle> articles = new List<NewsArticle>();

    public FakeNewsArticleRepository(params NewsArticle[] seed)
    {
        this.articles.AddRange(seed);
    }

    public Task<NewsArticle?> GetByIdAsync(string articleId, CancellationToken cancellationToken)
    {
        return Task.FromResult(this.articles.FirstOrDefault(article => article.Id == articleId));
    }

    public Task<NewsArticle?> GetPublishedBySlugAsync(string slug, CancellationToken cancellationToken)
    {
        return Task.FromResult(this.articles.FirstOrDefault(article => article.IsPubliclyVisible() && article.Slugs.Any(text => text.Value == slug)));
    }

    public Task<NewsArticle?> GetBySlugAsync(string slug, CancellationToken cancellationToken)
    {
        return Task.FromResult(this.articles.FirstOrDefault(article => article.Slugs.Any(text => text.Value == slug)));
    }

    public Task<PagedResult<NewsArticle>> GetPublishedPageAsync(int page, int pageSize, NewsArticleCategory? category, string? linkedParkId, CancellationToken cancellationToken)
    {
        IEnumerable<NewsArticle> filtered = this.articles.Where(article => article.IsPubliclyVisible());
        if (category.HasValue)
        {
            filtered = filtered.Where(article => article.Category == category.Value);
        }

        if (!string.IsNullOrWhiteSpace(linkedParkId))
        {
            filtered = filtered.Where(article => article.LinkedParkIds.Contains(linkedParkId));
        }

        List<NewsArticle> ordered = filtered.OrderByDescending(article => article.PublishedAtUtc).ToList();
        List<NewsArticle> items = ordered.Skip((page - 1) * pageSize).Take(pageSize).ToList();
        return Task.FromResult(new PagedResult<NewsArticle>(items, page, pageSize, ordered.Count));
    }

    public Task<IReadOnlyCollection<NewsArticle>> GetLatestPublishedAsync(int limit, CancellationToken cancellationToken)
    {
        List<NewsArticle> items = this.articles
            .Where(article => article.IsPubliclyVisible())
            .OrderByDescending(article => article.PublishedAtUtc)
            .Take(limit)
            .ToList();
        return Task.FromResult<IReadOnlyCollection<NewsArticle>>(items);
    }

    public Task<IReadOnlyCollection<NewsArticle>> GetPublishedSinceAsync(DateTime sinceUtc, int limit, CancellationToken cancellationToken)
    {
        List<NewsArticle> items = this.articles
            .Where(article => article.IsPubliclyVisible() && article.PublishedAtUtc >= sinceUtc)
            .OrderByDescending(article => article.PublishedAtUtc)
            .Take(limit)
            .ToList();
        return Task.FromResult<IReadOnlyCollection<NewsArticle>>(items);
    }

    public Task<IReadOnlyCollection<NewsArticle>> GetAllPublishedAsync(int limit, CancellationToken cancellationToken)
    {
        return this.GetLatestPublishedAsync(limit, cancellationToken);
    }

    public Task<PagedResult<NewsArticle>> GetAdminPageAsync(int page, int pageSize, NewsArticleStatus? status, string? search, CancellationToken cancellationToken)
    {
        IEnumerable<NewsArticle> filtered = this.articles;
        if (status.HasValue)
        {
            filtered = filtered.Where(article => article.Status == status.Value);
        }

        List<NewsArticle> ordered = filtered.OrderByDescending(article => article.UpdatedAtUtc).ToList();
        List<NewsArticle> items = ordered.Skip((page - 1) * pageSize).Take(pageSize).ToList();
        return Task.FromResult(new PagedResult<NewsArticle>(items, page, pageSize, ordered.Count));
    }

    public Task<NewsArticle> CreateAsync(NewsArticle article, CancellationToken cancellationToken)
    {
        if (string.IsNullOrWhiteSpace(article.Id))
        {
            article.Id = Guid.NewGuid().ToString();
        }

        this.articles.Add(article);
        return Task.FromResult(article);
    }

    public Task<NewsArticle?> UpdateAsync(NewsArticle article, CancellationToken cancellationToken)
    {
        int index = this.articles.FindIndex(existing => existing.Id == article.Id);
        if (index < 0)
        {
            return Task.FromResult<NewsArticle?>(null);
        }

        this.articles[index] = article;
        return Task.FromResult<NewsArticle?>(article);
    }

    public Task<bool> DeleteAsync(string articleId, CancellationToken cancellationToken)
    {
        int removed = this.articles.RemoveAll(article => article.Id == articleId);
        return Task.FromResult(removed > 0);
    }
}
