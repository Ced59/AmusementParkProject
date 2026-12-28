using AmusementPark.Application.Common.Results;
using AmusementPark.Application.Features.News.Results;
using AmusementPark.Core.Domain.News;
using AmusementPark.Core.Localization;
using AmusementPark.WebAPI.Contracts.Common;
using AmusementPark.WebAPI.Contracts.News;

namespace AmusementPark.WebAPI.Mappers;

public static class NewsHttpMappers
{
    public static NewsArticleDto ToHttp(this NewsArticleResult result)
    {
        ArgumentNullException.ThrowIfNull(result);

        NewsArticle article = result.Article;
        return new NewsArticleDto
        {
            Id = article.Id,
            Status = article.Status.ToString(),
            Category = article.Category.ToString(),
            Slugs = article.Slugs.ToHttp(),
            Titles = article.Titles.ToHttp(),
            Standfirsts = article.Standfirsts.ToHttp(),
            Blocks = article.Blocks.OrderBy(block => block.SortOrder).Select(ToHttp).ToList(),
            MetaDescriptions = article.MetaDescriptions.ToHttp(),
            AuthorName = article.AuthorName,
            AuthorId = article.AuthorId,
            EventDateUtc = article.EventDateUtc,
            PublishedAtUtc = article.PublishedAtUtc,
            CreatedAtUtc = article.CreatedAtUtc,
            UpdatedAtUtc = article.UpdatedAtUtc,
            Place = article.Place is null
                ? null
                : new NewsArticlePlaceDto
                {
                    Name = article.Place.Name,
                    City = article.Place.City,
                    Country = article.Place.Country,
                },
            Sources = article.Sources.Select(source => new NewsArticleSourceDto
            {
                Title = source.Title,
                Publisher = source.Publisher,
                PublishedAtUtc = source.PublishedAtUtc,
                Url = source.Url,
            }).ToList(),
            HeroImage = result.HeroImage?.ToHttp(),
            HeroImageCredit = article.HeroImageCredit,
            HeroImageIsIllustration = article.HeroImageIsIllustration,
            LinkedParks = result.LinkedParks.Select(park => park.ToHttp()).ToList(),
            LinkedParkItems = result.LinkedParkItems.Select(item => item.ToHttp()).ToList(),
        };
    }

    public static NewsArticleSummaryDto ToSummaryHttp(this NewsArticleResult result)
    {
        ArgumentNullException.ThrowIfNull(result);

        NewsArticle article = result.Article;
        return new NewsArticleSummaryDto
        {
            Id = article.Id,
            Category = article.Category.ToString(),
            Slugs = article.Slugs.ToHttp(),
            Titles = article.Titles.ToHttp(),
            Standfirsts = article.Standfirsts.ToHttp(),
            AuthorName = article.AuthorName,
            EventDateUtc = article.EventDateUtc,
            PublishedAtUtc = article.PublishedAtUtc,
            UpdatedAtUtc = article.UpdatedAtUtc,
            Place = article.Place is null
                ? null
                : new NewsArticlePlaceDto
                {
                    Name = article.Place.Name,
                    City = article.Place.City,
                    Country = article.Place.Country,
                },
            HeroImage = result.HeroImage?.ToHttp(),
            HeroImageCredit = article.HeroImageCredit,
            HeroImageIsIllustration = article.HeroImageIsIllustration,
            LinkedParkIds = article.LinkedParkIds.ToList(),
            LinkedParkItemIds = article.LinkedParkItemIds.ToList(),
        };
    }

    public static PagedResponseDto<NewsArticleSummaryDto> ToPagedSummaryHttp(this PagedResult<NewsArticleResult> page)
    {
        ArgumentNullException.ThrowIfNull(page);

        return page.ToPagedResponse(static item => item.ToSummaryHttp());
    }

    public static PagedResponseDto<NewsArticleDto> ToPagedHttp(this PagedResult<NewsArticleResult> page)
    {
        ArgumentNullException.ThrowIfNull(page);

        return page.ToPagedResponse(static item => item.ToHttp());
    }

    public static NewsArticle ToDomain(this NewsArticleUpsertRequestDto request)
    {
        ArgumentNullException.ThrowIfNull(request);

        NewsArticleCategory category = Enum.TryParse(request.Category, ignoreCase: true, out NewsArticleCategory parsedCategory)
            ? parsedCategory
            : NewsArticleCategory.News;

        return new NewsArticle
        {
            Id = request.Id ?? string.Empty,
            Category = category,
            Slugs = request.Slugs.ToDomain(),
            Titles = request.Titles.ToDomain(),
            Standfirsts = request.Standfirsts.ToDomain(),
            Blocks = request.Blocks.Select(ToDomain).ToList(),
            MetaDescriptions = request.MetaDescriptions.ToDomain(),
            AuthorName = request.AuthorName.Trim(),
            AuthorId = request.AuthorId,
            EventDateUtc = request.EventDateUtc,
            Place = request.Place is null
                ? null
                : new NewsArticlePlace
                {
                    Name = request.Place.Name,
                    City = request.Place.City,
                    Country = request.Place.Country,
                },
            Sources = request.Sources.Select(source => new NewsArticleSource
            {
                Title = source.Title,
                Publisher = source.Publisher,
                PublishedAtUtc = source.PublishedAtUtc,
                Url = source.Url,
            }).ToList(),
            HeroImageId = request.HeroImageId,
            HeroImageCredit = request.HeroImageCredit,
            HeroImageIsIllustration = request.HeroImageIsIllustration,
            LinkedParkIds = request.LinkedParkIds.Where(id => !string.IsNullOrWhiteSpace(id)).Select(id => id.Trim()).Distinct(StringComparer.OrdinalIgnoreCase).ToList(),
            LinkedParkItemIds = request.LinkedParkItemIds.Where(id => !string.IsNullOrWhiteSpace(id)).Select(id => id.Trim()).Distinct(StringComparer.OrdinalIgnoreCase).ToList(),
        };
    }

    private static NewsArticleBlockDto ToHttp(NewsArticleBlock block)
    {
        return new NewsArticleBlockDto
        {
            Id = block.Id,
            Type = block.Type.ToString(),
            SortOrder = block.SortOrder,
            HeadingLevel = block.HeadingLevel,
            Texts = block.Texts.ToHttp(),
            ImageId = block.ImageId,
        };
    }

    private static NewsArticleBlock ToDomain(NewsArticleBlockDto dto)
    {
        NewsArticleBlockType type = Enum.TryParse(dto.Type, ignoreCase: true, out NewsArticleBlockType parsedType)
            ? parsedType
            : NewsArticleBlockType.Paragraph;

        return new NewsArticleBlock
        {
            Id = string.IsNullOrWhiteSpace(dto.Id) ? Guid.NewGuid().ToString() : dto.Id,
            Type = type,
            SortOrder = dto.SortOrder,
            HeadingLevel = dto.HeadingLevel,
            Texts = dto.Texts.ToDomain(),
            ImageId = dto.ImageId,
        };
    }
}
