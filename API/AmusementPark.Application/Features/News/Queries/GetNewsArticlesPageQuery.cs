using AmusementPark.Application.Abstractions;
using AmusementPark.Application.Common.Results;
using AmusementPark.Application.Errors;
using AmusementPark.Application.Features.News.Results;
using AmusementPark.Core.Domain.News;

namespace AmusementPark.Application.Features.News.Queries;

public sealed record GetNewsArticlesPageQuery(int Page, int PageSize, NewsArticleCategory? Category, string? LinkedParkId)
    : IQuery<ApplicationResult<PagedResult<NewsArticleResult>>>;
