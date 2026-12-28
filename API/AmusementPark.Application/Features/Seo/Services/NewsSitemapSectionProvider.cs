using AmusementPark.Application.Features.News.Ports;
using AmusementPark.Application.Features.Seo.Models;
using AmusementPark.Application.Features.Seo.Ports;
using AmusementPark.Core.Domain.News;

namespace AmusementPark.Application.Features.Seo.Services;

/// <summary>
/// Sitemap Google News : uniquement les articles d'actualité publiés
/// depuis moins de 48 heures, avec l'extension news (publication,
/// langue, date, titre) exigée par Google Actualités.
/// </summary>
public sealed class NewsSitemapSectionProvider : ISitemapSectionProvider
{
    private const int RecentNewsArticleLimit = 1000;

    private readonly INewsArticleRepository newsArticleRepository;

    public NewsSitemapSectionProvider(INewsArticleRepository newsArticleRepository)
    {
        this.newsArticleRepository = newsArticleRepository;
    }

    public string Key => SitemapSectionKeys.NewsSitemap;

    public string FileName => "sitemap-news.xml";

    public string DisplayName => "Actualités récentes (Google News)";

    public async Task<IReadOnlyCollection<SitemapUrlEntry>> GetUrlsAsync(SitemapGenerationContext context, CancellationToken cancellationToken)
    {
        ArgumentNullException.ThrowIfNull(context);

        DateTime sinceUtc = DateTime.UtcNow.AddHours(-48);
        IReadOnlyCollection<NewsArticle> articles = await this.newsArticleRepository.GetPublishedSinceAsync(sinceUtc, RecentNewsArticleLimit, cancellationToken);
        return NewsSitemapUrlBuilder.BuildEntries(articles, context.SupportedLanguages, includeNewsMetadata: true);
    }
}
