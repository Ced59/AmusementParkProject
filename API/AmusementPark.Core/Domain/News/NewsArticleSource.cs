namespace AmusementPark.Core.Domain.News;

/// <summary>
/// Source structurée citée par un article d'actualité. Au moins une
/// source est exigée pour publier.
/// </summary>
public sealed class NewsArticleSource
{
    public string Title { get; set; } = string.Empty;

    public string Publisher { get; set; } = string.Empty;

    public DateTime? PublishedAtUtc { get; set; }

    public string Url { get; set; } = string.Empty;
}
