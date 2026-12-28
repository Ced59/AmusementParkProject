using AmusementPark.Core.Abstractions;
using AmusementPark.Core.Localization;

namespace AmusementPark.Core.Domain.News;

/// <summary>
/// Article d'actualité autonome : il n'appartient à aucun parc. Les
/// liaisons vers des parcs ou des éléments de parc sont optionnelles
/// (zéro, une ou plusieurs) et ne conditionnent ni l'existence ni la
/// publication de l'article.
/// </summary>
public sealed class NewsArticle : AuditableEntity
{
    public NewsArticleStatus Status { get; set; } = NewsArticleStatus.Draft;

    public NewsArticleCategory Category { get; set; } = NewsArticleCategory.News;

    /// <summary>
    /// Slugs localisés : un slug stable par langue, unique dans la
    /// collection des articles d'actualité.
    /// </summary>
    public List<LocalizedText> Slugs { get; set; } = new();

    public List<LocalizedText> Titles { get; set; } = new();

    public List<LocalizedText> Standfirsts { get; set; } = new();

    public List<NewsArticleBlock> Blocks { get; set; } = new();

    public List<LocalizedText> MetaDescriptions { get; set; } = new();

    /// <summary>
    /// Nom d'auteur affiché, champ libre de l'article : la signature
    /// (nominative ou rédaction) est choisie à la publication, jamais
    /// codée en dur.
    /// </summary>
    public string AuthorName { get; set; } = string.Empty;

    public string? AuthorId { get; set; }

    /// <summary>
    /// Date du fait rapporté, distincte des dates de publication.
    /// </summary>
    public DateTime EventDateUtc { get; set; }

    public DateTime? PublishedAtUtc { get; set; }

    public NewsArticlePlace? Place { get; set; }

    public List<NewsArticleSource> Sources { get; set; } = new();

    public string? HeroImageId { get; set; }

    public string? HeroImageCredit { get; set; }

    /// <summary>
    /// Vrai quand l'image principale est une illustration du lieu ou
    /// du sujet, et non une vue de l'événement lui-même : la légende
    /// publique doit alors le dire explicitement.
    /// </summary>
    public bool HeroImageIsIllustration { get; set; }

    public List<string> LinkedParkIds { get; set; } = new();

    public List<string> LinkedParkItemIds { get; set; } = new();

    public bool IsPubliclyVisible()
    {
        return Status == NewsArticleStatus.Published && PublishedAtUtc.HasValue;
    }

    public string? GetSlug(string languageCode)
    {
        return Slugs.FirstOrDefault(text => string.Equals(text.LanguageCode, languageCode, StringComparison.OrdinalIgnoreCase))?.Value;
    }
}
