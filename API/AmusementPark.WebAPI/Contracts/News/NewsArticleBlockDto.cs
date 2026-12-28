using AmusementPark.WebAPI.Contracts.Common;

namespace AmusementPark.WebAPI.Contracts.News;

public sealed class NewsArticleBlockDto
{
    public string Id { get; set; } = string.Empty;

    public string Type { get; set; } = string.Empty;

    public int SortOrder { get; set; }

    public int? HeadingLevel { get; set; }

    public List<LocalizedTextDto> Texts { get; set; } = new();

    public string? ImageId { get; set; }
}
