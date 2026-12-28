using AmusementPark.Application.Abstractions;
using AmusementPark.Application.Errors;
using AmusementPark.Application.Features.News.Results;

namespace AmusementPark.Application.Features.News.Commands;

public sealed record RetractNewsArticleCommand(string ArticleId)
    : ICommand<ApplicationResult<NewsArticleResult>>;
