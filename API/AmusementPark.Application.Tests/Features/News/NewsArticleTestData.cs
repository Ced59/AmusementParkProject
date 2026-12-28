using AmusementPark.Core.Domain.News;
using AmusementPark.Core.Localization;

namespace AmusementPark.Application.Tests.Features.News;

/// <summary>
/// Fabrique d'articles d'actualité de test, complets dans les huit
/// langues quand le test l'exige.
/// </summary>
public static class NewsArticleTestData
{
    public static readonly string[] LanguageCodes = { "de", "en", "es", "fr", "it", "nl", "pl", "pt" };

    public static NewsArticle CreateCompleteArticle(string id, string slug, NewsArticleStatus status = NewsArticleStatus.Draft, DateTime? publishedAtUtc = null)
    {
        return new NewsArticle
        {
            Id = id,
            Status = status,
            Category = NewsArticleCategory.Safety,
            Slugs = LanguageCodes.Select(code => new LocalizedText(code, slug)).ToList(),
            Titles = LanguageCodes.Select(code => new LocalizedText(code, $"Title {code}")).ToList(),
            Standfirsts = LanguageCodes.Select(code => new LocalizedText(code, $"Standfirst {code}")).ToList(),
            MetaDescriptions = LanguageCodes.Select(code => new LocalizedText(code, $"Meta {code}")).ToList(),
            Blocks = new List<NewsArticleBlock>
            {
                new NewsArticleBlock
                {
                    Id = "block-1",
                    Type = NewsArticleBlockType.Paragraph,
                    SortOrder = 0,
                    Texts = LanguageCodes.Select(code => new LocalizedText(code, $"Body {code}")).ToList(),
                },
            },
            AuthorName = "Rédaction Amusement Parks Fun",
            EventDateUtc = new DateTime(2026, 12, 27, 11, 30, 0, DateTimeKind.Utc),
            PublishedAtUtc = publishedAtUtc,
            Place = new NewsArticlePlace { Name = "Village des enfants", City = "La Grande-Motte", Country = "France" },
            Sources = new List<NewsArticleSource>
            {
                new NewsArticleSource { Title = "Communiqué du parquet", Publisher = "Parquet de Montpellier", Url = "https://example.test/source" },
            },
        };
    }
}
