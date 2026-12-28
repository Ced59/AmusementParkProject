using AmusementPark.Application.Abstractions;
using AmusementPark.Application.Common.Results;
using AmusementPark.Application.Errors;
using AmusementPark.Application.Features.News.Commands;
using AmusementPark.Application.Features.News.Ports;
using AmusementPark.Application.Features.News.Queries;
using AmusementPark.Application.Features.News.Results;
using AmusementPark.Application.Features.News.Services;
using AmusementPark.Core.Domain.News;
using AmusementPark.WebAPI.AdminPublicView;
using AmusementPark.WebAPI.Authorization;
using AmusementPark.WebAPI.Configuration;
using AmusementPark.WebAPI.Contracts.Common;
using AmusementPark.WebAPI.Contracts.News;
using AmusementPark.WebAPI.Filters;
using AmusementPark.WebAPI.Mappers;
using AmusementPark.WebAPI.OutputCaching;
using AmusementPark.WebAPI.Responses;
using Microsoft.AspNetCore.Authorization;
using Microsoft.AspNetCore.Http;
using Microsoft.AspNetCore.Mvc;
using Microsoft.AspNetCore.OutputCaching;
using Microsoft.Extensions.Options;

namespace AmusementPark.WebAPI.Controllers;

[ApiController]
[Route("news")]
public sealed class NewsController : ControllerBase
{
    private readonly IQueryHandler<GetNewsArticlesPageQuery, ApplicationResult<PagedResult<NewsArticleResult>>> getPageHandler;
    private readonly IQueryHandler<GetNewsArticleBySlugQuery, ApplicationResult<NewsArticleResult>> getBySlugHandler;
    private readonly IQueryHandler<GetLatestNewsArticlesQuery, ApplicationResult<IReadOnlyCollection<NewsArticleResult>>> getLatestHandler;
    private readonly IQueryHandler<GetAdminNewsArticlesPageQuery, ApplicationResult<PagedResult<NewsArticleResult>>> getAdminPageHandler;
    private readonly IQueryHandler<GetAdminNewsArticleByIdQuery, ApplicationResult<NewsArticleResult>> getAdminByIdHandler;
    private readonly ICommandHandler<UpsertNewsArticleCommand, ApplicationResult<NewsArticleResult>> upsertHandler;
    private readonly ICommandHandler<PublishNewsArticleCommand, ApplicationResult<NewsArticleResult>> publishHandler;
    private readonly ICommandHandler<RetractNewsArticleCommand, ApplicationResult<NewsArticleResult>> retractHandler;
    private readonly ICommandHandler<DeleteNewsArticleCommand, ApplicationResult> deleteHandler;
    private readonly INewsArticleRepository newsArticleRepository;
    private readonly NewsFeedXmlBuilder feedXmlBuilder;
    private readonly SeoSettings seoSettings;

    public NewsController(
        IQueryHandler<GetNewsArticlesPageQuery, ApplicationResult<PagedResult<NewsArticleResult>>> getPageHandler,
        IQueryHandler<GetNewsArticleBySlugQuery, ApplicationResult<NewsArticleResult>> getBySlugHandler,
        IQueryHandler<GetLatestNewsArticlesQuery, ApplicationResult<IReadOnlyCollection<NewsArticleResult>>> getLatestHandler,
        IQueryHandler<GetAdminNewsArticlesPageQuery, ApplicationResult<PagedResult<NewsArticleResult>>> getAdminPageHandler,
        IQueryHandler<GetAdminNewsArticleByIdQuery, ApplicationResult<NewsArticleResult>> getAdminByIdHandler,
        ICommandHandler<UpsertNewsArticleCommand, ApplicationResult<NewsArticleResult>> upsertHandler,
        ICommandHandler<PublishNewsArticleCommand, ApplicationResult<NewsArticleResult>> publishHandler,
        ICommandHandler<RetractNewsArticleCommand, ApplicationResult<NewsArticleResult>> retractHandler,
        ICommandHandler<DeleteNewsArticleCommand, ApplicationResult> deleteHandler,
        INewsArticleRepository newsArticleRepository,
        NewsFeedXmlBuilder feedXmlBuilder,
        IOptions<SeoSettings> seoSettings)
    {
        this.getPageHandler = getPageHandler;
        this.getBySlugHandler = getBySlugHandler;
        this.getLatestHandler = getLatestHandler;
        this.getAdminPageHandler = getAdminPageHandler;
        this.getAdminByIdHandler = getAdminByIdHandler;
        this.upsertHandler = upsertHandler;
        this.publishHandler = publishHandler;
        this.retractHandler = retractHandler;
        this.deleteHandler = deleteHandler;
        this.newsArticleRepository = newsArticleRepository;
        this.feedXmlBuilder = feedXmlBuilder;
        this.seoSettings = seoSettings.Value;
    }

    [HttpGet]
    [AllowAnonymous]
    [OutputCache(PolicyName = ApiOutputCachePolicyNames.PublicDataMedium)]
    [ProducesResponseType(typeof(PagedResponseDto<NewsArticleSummaryDto>), StatusCodes.Status200OK)]
    public async Task<IActionResult> GetPageAsync(
        [FromQuery] int page = 1,
        [FromQuery] int pageSize = 12,
        [FromQuery] string? category = null,
        [FromQuery] string? parkId = null,
        CancellationToken cancellationToken = default)
    {
        NewsArticleCategory? parsedCategory = Enum.TryParse(category, ignoreCase: true, out NewsArticleCategory value) ? value : null;
        ApplicationResult<PagedResult<NewsArticleResult>> result = await this.getPageHandler.HandleAsync(
            new GetNewsArticlesPageQuery(page, pageSize, parsedCategory, parkId),
            cancellationToken);

        if (!result.IsSuccess || result.Value is null)
        {
            return this.ToActionResult(result);
        }

        return this.Ok(result.Value.ToPagedSummaryHttp());
    }

    [HttpGet("latest")]
    [AllowAnonymous]
    [OutputCache(PolicyName = ApiOutputCachePolicyNames.PublicDataMedium)]
    [ProducesResponseType(typeof(IReadOnlyCollection<NewsArticleSummaryDto>), StatusCodes.Status200OK)]
    public async Task<IActionResult> GetLatestAsync([FromQuery] int limit = 3, CancellationToken cancellationToken = default)
    {
        ApplicationResult<IReadOnlyCollection<NewsArticleResult>> result = await this.getLatestHandler.HandleAsync(
            new GetLatestNewsArticlesQuery(limit),
            cancellationToken);

        if (!result.IsSuccess || result.Value is null)
        {
            return this.ToActionResult(result);
        }

        return this.Ok(result.Value.Select(item => item.ToSummaryHttp()).ToList());
    }

    [HttpGet("{slug}")]
    [AllowAnonymous]
    [OutputCache(PolicyName = ApiOutputCachePolicyNames.PublicDataMedium)]
    [ProducesResponseType(typeof(NewsArticleDto), StatusCodes.Status200OK)]
    public async Task<IActionResult> GetBySlugAsync([FromRoute] string slug, CancellationToken cancellationToken = default)
    {
        ApplicationResult<NewsArticleResult> result = await this.getBySlugHandler.HandleAsync(
            new GetNewsArticleBySlugQuery(slug, this.UserCanSeeNonVisible()),
            cancellationToken);

        if (!result.IsSuccess || result.Value is null)
        {
            return this.ToActionResult(result);
        }

        return this.Ok(result.Value.ToHttp());
    }

    [HttpGet("feed/{language}.xml")]
    [AllowAnonymous]
    [OutputCache(PolicyName = ApiOutputCachePolicyNames.PublicDataMedium)]
    [Produces("application/rss+xml")]
    public async Task<IActionResult> GetFeedAsync([FromRoute] string language, CancellationToken cancellationToken = default)
    {
        string normalizedLanguage = language.Trim().ToLowerInvariant();
        if (!this.seoSettings.SupportedLanguages.Contains(normalizedLanguage, StringComparer.OrdinalIgnoreCase))
        {
            return this.NotFound();
        }

        IReadOnlyCollection<NewsArticle> articles = await this.newsArticleRepository.GetLatestPublishedAsync(50, cancellationToken);
        string xml = this.feedXmlBuilder.BuildRss(
            articles,
            normalizedLanguage,
            this.seoSettings.PublicBaseUrl,
            "Amusement Parks Fun",
            "Amusement Parks Fun");
        return this.Content(xml, "application/rss+xml");
    }

    [HttpGet("/admin/news")]
    [Authorize(Roles = AuthorizationRoleGroups.Admin)]
    [RequireActivatedUnblockedUser]
    [ProducesResponseType(typeof(PagedResponseDto<NewsArticleDto>), StatusCodes.Status200OK)]
    public async Task<IActionResult> GetAdminPageAsync(
        [FromQuery] int page = 1,
        [FromQuery] int pageSize = 20,
        [FromQuery] string? status = null,
        [FromQuery] string? search = null,
        CancellationToken cancellationToken = default)
    {
        NewsArticleStatus? parsedStatus = Enum.TryParse(status, ignoreCase: true, out NewsArticleStatus value) ? value : null;
        ApplicationResult<PagedResult<NewsArticleResult>> result = await this.getAdminPageHandler.HandleAsync(
            new GetAdminNewsArticlesPageQuery(page, pageSize, parsedStatus, search),
            cancellationToken);

        if (!result.IsSuccess || result.Value is null)
        {
            return this.ToActionResult(result);
        }

        return this.Ok(result.Value.ToPagedHttp());
    }

    [HttpGet("/admin/news/{articleId}")]
    [Authorize(Roles = AuthorizationRoleGroups.Admin)]
    [RequireActivatedUnblockedUser]
    [ProducesResponseType(typeof(NewsArticleDto), StatusCodes.Status200OK)]
    public async Task<IActionResult> GetAdminByIdAsync([FromRoute] string articleId, CancellationToken cancellationToken = default)
    {
        ApplicationResult<NewsArticleResult> result = await this.getAdminByIdHandler.HandleAsync(
            new GetAdminNewsArticleByIdQuery(articleId),
            cancellationToken);

        if (!result.IsSuccess || result.Value is null)
        {
            return this.ToActionResult(result);
        }

        return this.Ok(result.Value.ToHttp());
    }

    [HttpPost("/admin/news")]
    [Authorize(Roles = AuthorizationRoleGroups.Admin)]
    [RequireActivatedUnblockedUser]
    [AdminAudit("news-article.upsert", "NewsArticle")]
    [InvalidatesPublicCache(PublicCacheScope.Data, PublicCacheScope.Seo)]
    [ProducesResponseType(typeof(NewsArticleDto), StatusCodes.Status200OK)]
    public async Task<IActionResult> UpsertAsync([FromBody] NewsArticleUpsertRequestDto request, CancellationToken cancellationToken = default)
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

    [HttpPut("/admin/news/{articleId}")]
    [Authorize(Roles = AuthorizationRoleGroups.Admin)]
    [RequireActivatedUnblockedUser]
    [AdminAudit("news-article.update", "NewsArticle", TargetIdRouteKey = "articleId")]
    [InvalidatesPublicCache(PublicCacheScope.Data, PublicCacheScope.Seo)]
    [ProducesResponseType(typeof(NewsArticleDto), StatusCodes.Status200OK)]
    public async Task<IActionResult> UpdateAsync([FromRoute] string articleId, [FromBody] NewsArticleUpsertRequestDto request, CancellationToken cancellationToken = default)
    {
        request.Id = articleId;
        return await this.UpsertAsync(request, cancellationToken);
    }

    [HttpPost("/admin/news/{articleId}/publish")]
    [Authorize(Roles = AuthorizationRoleGroups.Admin)]
    [RequireActivatedUnblockedUser]
    [AdminAudit("news-article.publish", "NewsArticle", TargetIdRouteKey = "articleId")]
    [InvalidatesPublicCache(PublicCacheScope.Data, PublicCacheScope.Seo)]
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

    [HttpPost("/admin/news/{articleId}/retract")]
    [Authorize(Roles = AuthorizationRoleGroups.Admin)]
    [RequireActivatedUnblockedUser]
    [AdminAudit("news-article.retract", "NewsArticle", TargetIdRouteKey = "articleId")]
    [InvalidatesPublicCache(PublicCacheScope.Data, PublicCacheScope.Seo)]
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

    [HttpDelete("/admin/news/{articleId}")]
    [Authorize(Roles = AuthorizationRoleGroups.Admin)]
    [RequireActivatedUnblockedUser]
    [AdminAudit("news-article.delete", "NewsArticle", TargetIdRouteKey = "articleId")]
    [InvalidatesPublicCache(PublicCacheScope.Data, PublicCacheScope.Seo)]
    public async Task<IActionResult> DeleteAsync([FromRoute] string articleId, CancellationToken cancellationToken = default)
    {
        ApplicationResult result = await this.deleteHandler.HandleAsync(new DeleteNewsArticleCommand(articleId), cancellationToken);
        if (!result.IsSuccess)
        {
            return this.ToActionResult(result);
        }

        return this.Ok(true);
    }

    private bool UserCanSeeNonVisible()
    {
        return this.HttpContext.UserCanSeeNonVisibleInPublicView();
    }
}
