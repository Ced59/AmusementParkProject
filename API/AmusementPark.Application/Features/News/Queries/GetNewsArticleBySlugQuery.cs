using AmusementPark.Application.Abstractions;
using AmusementPark.Application.Errors;
using AmusementPark.Application.Features.News.Results;

namespace AmusementPark.Application.Features.News.Queries;

public sealed record GetNewsArticleBySlugQuery(string Slug, bool IncludeUnpublished)
    : IQuery<ApplicationResult<NewsArticleResult>>;
