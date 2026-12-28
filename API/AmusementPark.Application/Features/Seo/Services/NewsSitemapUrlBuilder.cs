using AmusementPark.Application.Features.Seo.Models;
using AmusementPark.Core.Domain.News;
using AmusementPark.Core.Localization;

namespace AmusementPark.Application.Features.Seo.Services;

/// <summary>
/// Construit les URL publiques d'articles d'actualité pour les
/// sitemaps : une URL par langue disposant d'un slug et d'un titre.
/// </summary>
internal static class NewsSitemapUrlBuilder
{
    internal const string PublicationName = "Amusement Parks Fun";

    public static IReadOnlyCollection<SitemapUrlEntry> BuildEntries(
        IReadOnlyCollection<NewsArticle> articles,
        IReadOnlyCollection<string> supportedLanguages,
        bool includeNewsMetadata)
    {
        List<SitemapUrlEntry> entries = new List<SitemapUrlEntry>();
        foreach (NewsArticle article in articles)
        {
            if (!article.PublishedAtUtc.HasValue)
            {
                continue;
            }

            foreach (string languageCode in supportedLanguages)
            {
                string? slug = article.GetSlug(languageCode);
                string? title = GetLocalizedValue(article.Titles, languageCode);
                if (string.IsNullOrWhiteSpace(slug) || string.IsNullOrWhiteSpace(title))
                {
                    continue;
                }

                SitemapNewsEntry? news = null;
                if (includeNewsMetadata)
                {
                    news = new SitemapNewsEntry(PublicationName, languageCode, article.PublishedAtUtc.Value, title);
                }

                entries.Add(new SitemapUrlEntry(
                    $"/{languageCode.ToLowerInvariant()}/actualites/{slug}",
                    article.UpdatedAtUtc,
                    "monthly",
                    0.6m)
                {
                    News = news,
                });
            }
        }

        return entries;
    }

    private static string? GetLocalizedValue(IReadOnlyCollection<LocalizedText> texts, string languageCode)
    {
        return texts.FirstOrDefault(text => string.Equals(text.LanguageCode, languageCode, StringComparison.OrdinalIgnoreCase))?.Value;
    }
}
