namespace AmusementPark.WebAPI.Contracts.News;

public sealed class NewsArticleSourceDto
{
    public string Title { get; set; } = string.Empty;

    public string Publisher { get; set; } = string.Empty;

    public DateTime? PublishedAtUtc { get; set; }

    public string Url { get; set; } = string.Empty;
}
