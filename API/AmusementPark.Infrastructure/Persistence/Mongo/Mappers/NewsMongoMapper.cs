using AmusementPark.Core.Domain.News;
using AmusementPark.Infrastructure.Persistence.Mongo.Documents.News;

namespace AmusementPark.Infrastructure.Persistence.Mongo.Mappers;

public static class NewsMongoMapper
{
    public static NewsArticle ToDomain(this NewsArticleDocument document)
    {
        ArgumentNullException.ThrowIfNull(document);

        return new NewsArticle
        {
            Id = document.Id,
            CreatedAtUtc = document.CreatedAt,
            UpdatedAtUtc = document.UpdatedAt,
            Status = document.Status,
            Category = document.Category,
            Slugs = CommonMongoMappers.ToDomain(document.Slugs),
            Titles = CommonMongoMappers.ToDomain(document.Titles),
            Standfirsts = CommonMongoMappers.ToDomain(document.Standfirsts),
            Blocks = document.Blocks.Select(ToDomain).ToList(),
            MetaDescriptions = CommonMongoMappers.ToDomain(document.MetaDescriptions),
            AuthorName = document.AuthorName,
            AuthorId = document.AuthorId,
            EventDateUtc = document.EventDateUtc,
            PublishedAtUtc = document.PublishedAtUtc,
            Place = document.Place is null
                ? null
                : new NewsArticlePlace
                {
                    Name = document.Place.Name,
                    City = document.Place.City,
                    Country = document.Place.Country,
                },
            Sources = document.Sources.Select(source => new NewsArticleSource
            {
                Title = source.Title,
                Publisher = source.Publisher,
                PublishedAtUtc = source.PublishedAtUtc,
                Url = source.Url,
            }).ToList(),
            HeroImageId = document.HeroImageId,
            HeroImageCredit = document.HeroImageCredit,
            HeroImageIsIllustration = document.HeroImageIsIllustration,
            LinkedParkIds = document.LinkedParkIds.ToList(),
            LinkedParkItemIds = document.LinkedParkItemIds.ToList(),
        };
    }

    public static NewsArticleDocument ToDocument(this NewsArticle entity)
    {
        ArgumentNullException.ThrowIfNull(entity);

        return new NewsArticleDocument
        {
            Id = entity.Id,
            CreatedAt = entity.CreatedAtUtc,
            UpdatedAt = entity.UpdatedAtUtc,
            Status = entity.Status,
            Category = entity.Category,
            Slugs = CommonMongoMappers.ToDocuments(entity.Slugs),
            Titles = CommonMongoMappers.ToDocuments(entity.Titles),
            Standfirsts = CommonMongoMappers.ToDocuments(entity.Standfirsts),
            Blocks = entity.Blocks.Select(ToDocument).ToList(),
            MetaDescriptions = CommonMongoMappers.ToDocuments(entity.MetaDescriptions),
            AuthorName = entity.AuthorName,
            AuthorId = entity.AuthorId,
            EventDateUtc = entity.EventDateUtc,
            PublishedAtUtc = entity.PublishedAtUtc,
            Place = entity.Place is null
                ? null
                : new NewsArticlePlaceDocument
                {
                    Name = entity.Place.Name,
                    City = entity.Place.City,
                    Country = entity.Place.Country,
                },
            Sources = entity.Sources.Select(source => new NewsArticleSourceDocument
            {
                Title = source.Title,
                Publisher = source.Publisher,
                PublishedAtUtc = source.PublishedAtUtc,
                Url = source.Url,
            }).ToList(),
            HeroImageId = entity.HeroImageId,
            HeroImageCredit = entity.HeroImageCredit,
            HeroImageIsIllustration = entity.HeroImageIsIllustration,
            LinkedParkIds = entity.LinkedParkIds.ToList(),
            LinkedParkItemIds = entity.LinkedParkItemIds.ToList(),
        };
    }

    private static NewsArticleBlock ToDomain(NewsArticleBlockDocument document)
    {
        return new NewsArticleBlock
        {
            Id = document.Id,
            Type = document.Type,
            SortOrder = document.SortOrder,
            HeadingLevel = document.HeadingLevel,
            Texts = CommonMongoMappers.ToDomain(document.Texts),
            ImageId = document.ImageId,
        };
    }

    private static NewsArticleBlockDocument ToDocument(NewsArticleBlock entity)
    {
        return new NewsArticleBlockDocument
        {
            Id = entity.Id,
            Type = entity.Type,
            SortOrder = entity.SortOrder,
            HeadingLevel = entity.HeadingLevel,
            Texts = CommonMongoMappers.ToDocuments(entity.Texts),
            ImageId = entity.ImageId,
        };
    }
}
