using System.Text.RegularExpressions;
using AmusementPark.Application.Common.Results;
using AmusementPark.Application.Features.News.Ports;
using AmusementPark.Core.Domain.News;
using AmusementPark.Infrastructure.Configuration.Mongo;
using AmusementPark.Infrastructure.Persistence.Mongo.Documents.News;
using AmusementPark.Infrastructure.Persistence.Mongo.Mappers;
using MongoDB.Driver;

namespace AmusementPark.Infrastructure.Persistence.Mongo.Repositories;

public sealed class NewsArticleRepository : INewsArticleRepository
{
    private readonly IMongoCollection<NewsArticleDocument> collection;

    public NewsArticleRepository(IMongoDatabase database, MongoDbSettings settings)
    {
        this.collection = database.GetCollection<NewsArticleDocument>(settings.NewsArticlesCollectionName);
    }

    public async Task<NewsArticle?> GetByIdAsync(string articleId, CancellationToken cancellationToken)
    {
        FilterDefinition<NewsArticleDocument> filter = Builders<NewsArticleDocument>.Filter.Eq(document => document.Id, articleId);
        NewsArticleDocument? document = await this.collection.Find(filter).FirstOrDefaultAsync(cancellationToken);
        return document?.ToDomain();
    }

    public async Task<NewsArticle?> GetPublishedBySlugAsync(string slug, CancellationToken cancellationToken)
    {
        FilterDefinition<NewsArticleDocument> filter = PublishedFilter()
            & Builders<NewsArticleDocument>.Filter.ElemMatch(document => document.Slugs, slugDocument => slugDocument.Value == slug);
        NewsArticleDocument? document = await this.collection.Find(filter).FirstOrDefaultAsync(cancellationToken);
        return document?.ToDomain();
    }

    public async Task<NewsArticle?> GetBySlugAsync(string slug, CancellationToken cancellationToken)
    {
        FilterDefinition<NewsArticleDocument> filter = Builders<NewsArticleDocument>.Filter.ElemMatch(
            document => document.Slugs,
            slugDocument => slugDocument.Value == slug);
        NewsArticleDocument? document = await this.collection.Find(filter).FirstOrDefaultAsync(cancellationToken);
        return document?.ToDomain();
    }

    public async Task<PagedResult<NewsArticle>> GetPublishedPageAsync(
        int page,
        int pageSize,
        NewsArticleCategory? category,
        string? linkedParkId,
        CancellationToken cancellationToken)
    {
        FilterDefinition<NewsArticleDocument> filter = PublishedFilter();
        if (category.HasValue)
        {
            filter &= Builders<NewsArticleDocument>.Filter.Eq(document => document.Category, category.Value);
        }

        if (!string.IsNullOrWhiteSpace(linkedParkId))
        {
            filter &= Builders<NewsArticleDocument>.Filter.AnyEq(document => document.LinkedParkIds, linkedParkId);
        }

        long totalItems = await this.collection.CountDocumentsAsync(filter, cancellationToken: cancellationToken);
        List<NewsArticleDocument> documents = await this.collection.Find(filter)
            .SortByDescending(document => document.PublishedAtUtc)
            .ThenByDescending(document => document.UpdatedAt)
            .Skip((page - 1) * pageSize)
            .Limit(pageSize)
            .ToListAsync(cancellationToken);

        return new PagedResult<NewsArticle>(documents.Select(document => document.ToDomain()).ToList(), page, pageSize, totalItems);
    }

    public async Task<IReadOnlyCollection<NewsArticle>> GetLatestPublishedAsync(int limit, CancellationToken cancellationToken)
    {
        List<NewsArticleDocument> documents = await this.collection.Find(PublishedFilter())
            .SortByDescending(document => document.PublishedAtUtc)
            .ThenByDescending(document => document.UpdatedAt)
            .Limit(limit)
            .ToListAsync(cancellationToken);
        return documents.Select(document => document.ToDomain()).ToList();
    }

    public async Task<IReadOnlyCollection<NewsArticle>> GetPublishedSinceAsync(DateTime sinceUtc, int limit, CancellationToken cancellationToken)
    {
        FilterDefinition<NewsArticleDocument> filter = PublishedFilter()
            & Builders<NewsArticleDocument>.Filter.Gte(document => document.PublishedAtUtc, sinceUtc);
        List<NewsArticleDocument> documents = await this.collection.Find(filter)
            .SortByDescending(document => document.PublishedAtUtc)
            .Limit(limit)
            .ToListAsync(cancellationToken);
        return documents.Select(document => document.ToDomain()).ToList();
    }

    public async Task<IReadOnlyCollection<NewsArticle>> GetAllPublishedAsync(int limit, CancellationToken cancellationToken)
    {
        List<NewsArticleDocument> documents = await this.collection.Find(PublishedFilter())
            .SortByDescending(document => document.PublishedAtUtc)
            .Limit(limit)
            .ToListAsync(cancellationToken);
        return documents.Select(document => document.ToDomain()).ToList();
    }

    public async Task<PagedResult<NewsArticle>> GetAdminPageAsync(int page, int pageSize, NewsArticleStatus? status, string? search, CancellationToken cancellationToken)
    {
        FilterDefinition<NewsArticleDocument> filter = Builders<NewsArticleDocument>.Filter.Empty;
        if (status.HasValue)
        {
            filter &= Builders<NewsArticleDocument>.Filter.Eq(document => document.Status, status.Value);
        }

        if (!string.IsNullOrWhiteSpace(search))
        {
            MongoDB.Bson.BsonRegularExpression pattern = new MongoDB.Bson.BsonRegularExpression(Regex.Escape(search.Trim()), "i");
            filter &= Builders<NewsArticleDocument>.Filter.Or(
                Builders<NewsArticleDocument>.Filter.Regex(document => document.AuthorName, pattern),
                Builders<NewsArticleDocument>.Filter.ElemMatch(
                    document => document.Titles,
                    Builders<AmusementPark.Infrastructure.Persistence.Mongo.Documents.Common.LocalizedTextDocument>.Filter.Regex(title => title.Value, pattern)));
        }

        long totalItems = await this.collection.CountDocumentsAsync(filter, cancellationToken: cancellationToken);
        List<NewsArticleDocument> documents = await this.collection.Find(filter)
            .SortByDescending(document => document.UpdatedAt)
            .Skip((page - 1) * pageSize)
            .Limit(pageSize)
            .ToListAsync(cancellationToken);

        return new PagedResult<NewsArticle>(documents.Select(document => document.ToDomain()).ToList(), page, pageSize, totalItems);
    }

    public async Task<NewsArticle> CreateAsync(NewsArticle article, CancellationToken cancellationToken)
    {
        if (string.IsNullOrWhiteSpace(article.Id))
        {
            article.Id = Guid.NewGuid().ToString();
        }

        article.CreatedAtUtc = DateTime.UtcNow;
        article.UpdatedAtUtc = article.CreatedAtUtc;
        await this.collection.InsertOneAsync(article.ToDocument(), cancellationToken: cancellationToken);
        return article;
    }

    public async Task<NewsArticle?> UpdateAsync(NewsArticle article, CancellationToken cancellationToken)
    {
        article.Touch();
        ReplaceOneResult result = await this.collection.ReplaceOneAsync(
            Builders<NewsArticleDocument>.Filter.Eq(document => document.Id, article.Id),
            article.ToDocument(),
            cancellationToken: cancellationToken);
        return result.MatchedCount == 0 ? null : article;
    }

    public async Task<bool> DeleteAsync(string articleId, CancellationToken cancellationToken)
    {
        DeleteResult result = await this.collection.DeleteOneAsync(
            Builders<NewsArticleDocument>.Filter.Eq(document => document.Id, articleId),
            cancellationToken);
        return result.DeletedCount > 0;
    }

    private static FilterDefinition<NewsArticleDocument> PublishedFilter()
    {
        return Builders<NewsArticleDocument>.Filter.Eq(document => document.Status, NewsArticleStatus.Published)
            & Builders<NewsArticleDocument>.Filter.Ne(document => document.PublishedAtUtc, null);
    }
}
