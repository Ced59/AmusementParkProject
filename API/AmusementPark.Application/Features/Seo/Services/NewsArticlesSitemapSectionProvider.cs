using AmusementPark.Application.Features.News.Ports;
using AmusementPark.Application.Features.Seo.Models;
using AmusementPark.Application.Features.Seo.Ports;
using AmusementPark.Core.Domain.News;

namespace AmusementPark.Application.Features.Seo.Services;

/// <summary>
/// Archive durable des articles d'actualité publiés : toutes les
/// langues disposant d'un slug et d'un titre, sans fenêtre de temps.
/// </summary>
public sealed class NewsArticlesSitemapSectionProvider : ISitemapSectionProvider
{
    private const int PublicNewsArticleLimit = 50000;

    private readonly INewsArticleRepository newsArticleRepository;

    public NewsArticlesSitemapSectionProvider(INewsArticleRepository newsArticleRepository)
    {
        this.newsArticleRepository = newsArticleRepository;
    }

    public string Key => SitemapSectionKeys.NewsArticles;

    public string FileName => "news-articles.xml";

    public string DisplayName => "Articles d'actualité";

    public async Task<IReadOnlyCollection<SitemapUrlEntry>> GetUrlsAsync(SitemapGenerationContext context, CancellationToken cancellationToken)
    {
        ArgumentNullException.ThrowIfNull(context);

        IReadOnlyCollection<NewsArticle> articles = await this.newsArticleRepository.GetAllPublishedAsync(PublicNewsArticleLimit, cancellationToken);
        return NewsSitemapUrlBuilder.BuildEntries(articles, context.SupportedLanguages, includeNewsMetadata: false);
    }
}
