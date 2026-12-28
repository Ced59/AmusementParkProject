using AmusementPark.Application.Abstractions;
using AmusementPark.Application.Errors;
using AmusementPark.Application.Features.News.Commands;
using AmusementPark.Application.Features.News.Ports;
using AmusementPark.Application.Features.News.Results;
using AmusementPark.Application.Features.News.Services;
using AmusementPark.Core.Domain.News;
using AmusementPark.Core.Localization;
using AmusementPark.WebAPI.Authorization;
using AmusementPark.WebAPI.Contracts.News;
using AmusementPark.WebAPI.Filters;
using AmusementPark.WebAPI.Mappers;
using AmusementPark.WebAPI.OutputCaching;
using AmusementPark.WebAPI.Responses;
using Microsoft.AspNetCore.Authorization;
using Microsoft.AspNetCore.Http;
using Microsoft.AspNetCore.Mvc;

namespace AmusementPark.WebAPI.Controllers;

/// <summary>
/// Famille « news » du park data editor : les articles d'actualité
/// autonomes ne sont pas une section du graphe parc (ils n'ont pas de
/// parc propriétaire), ils disposent donc de leurs propres lots
/// Preview/Apply, sans passer par le workbench ni le gate historique.
/// La publication reste une action explicite et séparée. La
/// publication Facebook d'un article publié passe par le workflow
/// social générique (résolution du brouillon depuis l'URL publique
/// /{langue}/actualites/{slug}, puis publication explicite) : elle
/// n'est jamais automatique.
/// </summary>
[ApiController]
[Route("park-data-editor/news")]
[Authorize(Policy = AuthorizationPolicyNames.ParkDataEditorToken)]
[AllowParkDataEditorToken]
[RequireActivatedUnblockedUser]
[InvalidatesPublicCache(PublicCacheScope.Data, PublicCacheScope.Seo, EvictOutputCache = false)]
public sealed class ParkDataEditorNewsController : ControllerBase
{
    private readonly ICommandHandler<UpsertNewsArticleCommand, ApplicationResult<NewsArticleResult>> upsertHandler;
    private readonly ICommandHandler<PublishNewsArticleCommand, ApplicationResult<NewsArticleResult>> publishHandler;
    private readonly ICommandHandler<RetractNewsArticleCommand, ApplicationResult<NewsArticleResult>> retractHandler;
    private readonly INewsArticleRepository newsArticleRepository;
    private readonly NewsArticlePublicationValidator publicationValidator;

    public ParkDataEditorNewsController(
        ICommandHandler<UpsertNewsArticleCommand, ApplicationResult<NewsArticleResult>> upsertHandler,
        ICommandHandler<PublishNewsArticleCommand, ApplicationResult<NewsArticleResult>> publishHandler,
        ICommandHandler<RetractNewsArticleCommand, ApplicationResult<NewsArticleResult>> retractHandler,
        INewsArticleRepository newsArticleRepository,
        NewsArticlePublicationValidator publicationValidator)
    {
        this.upsertHandler = upsertHandler;
        this.publishHandler = publishHandler;
        this.retractHandler = retractHandler;
        this.newsArticleRepository = newsArticleRepository;
        this.publicationValidator = publicationValidator;
    }

    [HttpPost("preview")]
    [AdminAudit("park-data-editor.news.preview", "NewsArticle")]
    [ProducesResponseType(typeof(NewsArticlePreviewResultDto), StatusCodes.Status200OK)]
    public async Task<IActionResult> PreviewAsync([FromBody] NewsArticleUpsertRequestDto request, CancellationToken cancellationToken = default)
    {
        NewsArticle article = request.ToDomain();
        NewsArticlePreviewResultDto result = new NewsArticlePreviewResultDto();

        foreach (LocalizedText slug in article.Slugs)
        {
            if (string.IsNullOrWhiteSpace(slug.Value))
            {
                continue;
            }

            NewsArticle? other = await this.newsArticleRepository.GetBySlugAsync(slug.Value.Trim(), cancellationToken);
            if (other is not null && !string.Equals(other.Id, article.Id, StringComparison.OrdinalIgnoreCase))
            {
                result.Errors.Add($"Slug conflict for language '{slug.LanguageCode}'.");
            }
        }

        IReadOnlyCollection<string> problems = this.publicationValidator.Validate(article);
        result.PublicationProblems = problems.ToList();
        result.IsCompleteForPublication = problems.Count == 0;
        result.CanApply = result.Errors.Count == 0;
        return this.Ok(result);
    }

    [HttpPost("apply")]
    [AdminAudit("park-data-editor.news.apply", "NewsArticle")]
    [ProducesResponseType(typeof(NewsArticleDto), StatusCodes.Status200OK)]
    public async Task<IActionResult> ApplyAsync([FromBody] NewsArticleUpsertRequestDto request, CancellationToken cancellationToken = default)
    {
        ApplicationResult<NewsArticleResult> result = await this.upsertHandler.HandleAsync(
            new UpsertNewsArticleCommand(request.ToDomain()),
            cancellationToken);

        if (!result.IsSuccess || result.Value is null)
        {
            return this.ToActionResult(result);
        }

        return this.Ok(result.Value.ToHttp());
    }

    [HttpPost("{articleId}/publish")]
    [AdminAudit("park-data-editor.news.publish", "NewsArticle", TargetIdRouteKey = "articleId")]
    [ProducesResponseType(typeof(NewsArticleDto), StatusCodes.Status200OK)]
    public async Task<IActionResult> PublishAsync([FromRoute] string articleId, CancellationToken cancellationToken = default)
    {
        ApplicationResult<NewsArticleResult> result = await this.publishHandler.HandleAsync(
            new PublishNewsArticleCommand(articleId),
            cancellationToken);

        if (!result.IsSuccess || result.Value is null)
        {
            return this.ToActionResult(result);
        }

        return this.Ok(result.Value.ToHttp());
    }

    [HttpPost("{articleId}/retract")]
    [AdminAudit("park-data-editor.news.retract", "NewsArticle", TargetIdRouteKey = "articleId")]
    [ProducesResponseType(typeof(NewsArticleDto), StatusCodes.Status200OK)]
    public async Task<IActionResult> RetractAsync([FromRoute] string articleId, CancellationToken cancellationToken = default)
    {
        ApplicationResult<NewsArticleResult> result = await this.retractHandler.HandleAsync(
            new RetractNewsArticleCommand(articleId),
            cancellationToken);

        if (!result.IsSuccess || result.Value is null)
        {
            return this.ToActionResult(result);
        }

        return this.Ok(result.Value.ToHttp());
    }
}
