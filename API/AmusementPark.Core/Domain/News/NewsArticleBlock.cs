using AmusementPark.Core.Localization;

namespace AmusementPark.Core.Domain.News;

/// <summary>
/// Bloc ordonné du corps d'un article d'actualité. Les textes sont
/// localisés dans les huit langues supportées.
/// </summary>
public sealed class NewsArticleBlock
{
    public string Id { get; set; } = Guid.NewGuid().ToString();

    public NewsArticleBlockType Type { get; set; } = NewsArticleBlockType.Paragraph;

    public int SortOrder { get; set; }

    public int? HeadingLevel { get; set; }

    public List<LocalizedText> Texts { get; set; } = new();

    public string? ImageId { get; set; }
}
