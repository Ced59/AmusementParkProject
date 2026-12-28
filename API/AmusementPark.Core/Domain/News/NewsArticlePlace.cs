namespace AmusementPark.Core.Domain.News;

/// <summary>
/// Lieu libre d'un article d'actualité, pour les sujets sans parc du
/// catalogue (fête foraine, salon, lieu éphémère).
/// </summary>
public sealed class NewsArticlePlace
{
    public string Name { get; set; } = string.Empty;

    public string City { get; set; } = string.Empty;

    public string Country { get; set; } = string.Empty;
}
