namespace AmusementPark.Application.Features.Seo.Models;

/// <summary>
/// URL publique candidate pour un sitemap.
/// </summary>
public sealed record SitemapUrlEntry(string RelativePath, DateTime? LastModifiedUtc = null, string? ChangeFrequency = null, decimal? Priority = null)
{
    /// <summary>
    /// Images publiques de la page, exposées via l'extension image du
    /// sitemap. Vide par défaut : aucune extension n'est émise pour les URL
    /// sans image rattachée.
    /// </summary>
    public IReadOnlyCollection<SitemapImageEntry> Images { get; init; } = Array.Empty<SitemapImageEntry>();

    /// <summary>
    /// Vidéos publiques hébergées par la page, exposées via l'extension
    /// vidéo du sitemap. Vide par défaut : aucune extension n'est émise
    /// pour les URL sans vidéo éligible rattachée.
    /// </summary>
    public IReadOnlyCollection<SitemapVideoEntry> Videos { get; init; } = Array.Empty<SitemapVideoEntry>();

    /// <summary>
    /// Métadonnées Google News de la page. Null par défaut : l'extension
    /// news n'est émise que pour les articles d'actualité récents.
    /// </summary>
    public SitemapNewsEntry? News { get; init; }
}
