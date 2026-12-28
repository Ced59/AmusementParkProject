using System.ComponentModel.DataAnnotations;
using AmusementPark.WebAPI.Contracts.Common;

namespace AmusementPark.WebAPI.Contracts.News;

/// <summary>
/// Corps d'écriture d'un article d'actualité (admin et park data
/// editor). Le statut n'y figure pas : création en brouillon,
/// publication et retrait par des routes dédiées.
/// </summary>
public sealed class NewsArticleUpsertRequestDto
{
    public string? Id { get; set; }

    [Required]
    public string Category { get; set; } = string.Empty;

    public List<LocalizedTextDto> Slugs { get; set; } = new();

    public List<LocalizedTextDto> Titles { get; set; } = new();

    public List<LocalizedTextDto> Standfirsts { get; set; } = new();

    public List<NewsArticleBlockDto> Blocks { get; set; } = new();

    public List<LocalizedTextDto> MetaDescriptions { get; set; } = new();

    public string AuthorName { get; set; } = string.Empty;

    public string? AuthorId { get; set; }

    public DateTime EventDateUtc { get; set; }

    public NewsArticlePlaceDto? Place { get; set; }

    public List<NewsArticleSourceDto> Sources { get; set; } = new();

    public string? HeroImageId { get; set; }

    public string? HeroImageCredit { get; set; }

    public bool HeroImageIsIllustration { get; set; }

    public List<string> LinkedParkIds { get; set; } = new();

    public List<string> LinkedParkItemIds { get; set; } = new();
}
