using AmusementPark.Application.Abstractions;
using AmusementPark.Application.Errors;
using AmusementPark.Application.Features.News.Results;
using AmusementPark.Core.Domain.News;

namespace AmusementPark.Application.Features.News.Commands;

/// <summary>
/// Crée ou met à jour un article d'actualité en brouillon. La
/// publication est une commande séparée et explicite.
/// </summary>
public sealed record UpsertNewsArticleCommand(NewsArticle Article)
    : ICommand<ApplicationResult<NewsArticleResult>>;
