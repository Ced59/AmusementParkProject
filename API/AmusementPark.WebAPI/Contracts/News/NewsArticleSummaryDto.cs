using AmusementPark.WebAPI.Contracts.Common;
using AmusementPark.WebAPI.Contracts.Images;

namespace AmusementPark.WebAPI.Contracts.News;

/// <summary>
/// Forme carte d'un article d'actualité, pour le fil, l'accueil et les
/// blocs « actualités liées » : pas de corps d'article.
/// </summary>
public sealed class NewsArticleSummaryDto
{
    public string Id { get; set; } = string.Empty;

    public string Category { get; set; } = string.Empty;

    public List<LocalizedTextDto> Slugs { get; set; } = new();

    public List<LocalizedTextDto> Titles { get; set; } = new();

    public List<LocalizedTextDto> Standfirsts { get; set; } = new();

    public string AuthorName { get; set; } = string.Empty;

    public DateTime EventDateUtc { get; set; }

    public DateTime? PublishedAtUtc { get; set; }

    public DateTime UpdatedAtUtc { get; set; }

    public NewsArticlePlaceDto? Place { get; set; }

    public ImageDto? HeroImage { get; set; }

    public string? HeroImageCredit { get; set; }

    public bool HeroImageIsIllustration { get; set; }

    public List<string> LinkedParkIds { get; set; } = new();

    public List<string> LinkedParkItemIds { get; set; } = new();
}
