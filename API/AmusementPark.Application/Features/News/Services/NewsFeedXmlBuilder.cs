using System.Globalization;
using System.Security;
using AmusementPark.Core.Domain.News;
using AmusementPark.Core.Localization;

namespace AmusementPark.Application.Features.News.Services;

/// <summary>
/// Construit le flux RSS 2.0 du fil d'actualité pour une langue :
/// titre, chapô, dates et lien canonique de chaque article publié.
/// </summary>
public sealed class NewsFeedXmlBuilder
{
    public string BuildRss(IReadOnlyCollection<NewsArticle> articles, string languageCode, string publicBaseUrl, string feedTitle, string feedDescription)
    {
        ArgumentNullException.ThrowIfNull(articles);

        string normalizedBaseUrl = publicBaseUrl.Trim().TrimEnd('/');
        string normalizedLanguage = languageCode.Trim().ToLowerInvariant();

        List<string> lines = new List<string>
        {
            "<?xml version=\"1.0\" encoding=\"UTF-8\"?>",
            "<rss version=\"2.0\">",
            "<channel>",
            $"<title>{Escape(feedTitle)}</title>",
            $"<link>{Escape(normalizedBaseUrl + "/" + normalizedLanguage + "/actualites")}</link>",
            $"<description>{Escape(feedDescription)}</description>",
            $"<language>{Escape(normalizedLanguage)}</language>",
        };

        foreach (NewsArticle article in articles)
        {
            string? slug = article.GetSlug(normalizedLanguage);
            string? title = GetLocalizedValue(article.Titles, normalizedLanguage);
            if (string.IsNullOrWhiteSpace(slug) || string.IsNullOrWhiteSpace(title) || !article.PublishedAtUtc.HasValue)
            {
                continue;
            }

            string link = $"{normalizedBaseUrl}/{normalizedLanguage}/actualites/{slug}";
            string? standfirst = GetLocalizedValue(article.Standfirsts, normalizedLanguage);
            lines.Add("<item>");
            lines.Add($"<title>{Escape(title)}</title>");
            lines.Add($"<link>{Escape(link)}</link>");
            lines.Add($"<guid isPermaLink=\"true\">{Escape(link)}</guid>");
            if (!string.IsNullOrWhiteSpace(standfirst))
            {
                lines.Add($"<description>{Escape(standfirst)}</description>");
            }

            lines.Add($"<pubDate>{article.PublishedAtUtc.Value.ToUniversalTime().ToString("ddd, dd MMM yyyy HH:mm:ss 'GMT'", CultureInfo.InvariantCulture)}</pubDate>");
            lines.Add($"<category>{Escape(article.Category.ToString())}</category>");
            lines.Add("</item>");
        }

        lines.Add("</channel>");
        lines.Add("</rss>");
        return string.Join("\n", lines);
    }

    private static string? GetLocalizedValue(IReadOnlyCollection<LocalizedText> texts, string languageCode)
    {
        return texts.FirstOrDefault(text => string.Equals(text.LanguageCode, languageCode, StringComparison.OrdinalIgnoreCase))?.Value;
    }

    private static string Escape(string value)
    {
        return SecurityElement.Escape(value) ?? string.Empty;
    }
}
