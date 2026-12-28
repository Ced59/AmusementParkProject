using AmusementPark.Application.Abstractions;
using AmusementPark.Application.Common.Results;
using AmusementPark.Application.Errors;
using AmusementPark.Application.Features.News.Results;
using AmusementPark.Core.Domain.News;

namespace AmusementPark.Application.Features.News.Queries;

public sealed record GetAdminNewsArticlesPageQuery(int Page, int PageSize, NewsArticleStatus? Status, string? Search)
    : IQuery<ApplicationResult<PagedResult<NewsArticleResult>>>;
