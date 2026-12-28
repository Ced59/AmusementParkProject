using AmusementPark.WebAPI.Contracts.Common;
using AmusementPark.WebAPI.Contracts.Images;
using AmusementPark.WebAPI.Contracts.ParkItems;
using AmusementPark.WebAPI.Contracts.Parks;

namespace AmusementPark.WebAPI.Contracts.News;

public sealed class NewsArticleDto
{
    public string Id { get; set; } = string.Empty;

    public string Status { get; set; } = string.Empty;

    public string Category { get; set; } = string.Empty;

    public List<LocalizedTextDto> Slugs { get; set; } = new();

    public List<LocalizedTextDto> Titles { get; set; } = new();

    public List<LocalizedTextDto> Standfirsts { get; set; } = new();

    public List<NewsArticleBlockDto> Blocks { get; set; } = new();

    public List<LocalizedTextDto> MetaDescriptions { get; set; } = new();

    public string AuthorName { get; set; } = string.Empty;

    public string? AuthorId { get; set; }

    public DateTime EventDateUtc { get; set; }

    public DateTime? PublishedAtUtc { get; set; }

    public DateTime CreatedAtUtc { get; set; }

    public DateTime UpdatedAtUtc { get; set; }

    public NewsArticlePlaceDto? Place { get; set; }

    public List<NewsArticleSourceDto> Sources { get; set; } = new();

    public ImageDto? HeroImage { get; set; }

    public string? HeroImageCredit { get; set; }

    public bool HeroImageIsIllustration { get; set; }

    public List<ParkDto> LinkedParks { get; set; } = new();

    public List<ParkItemDto> LinkedParkItems { get; set; } = new();
}
