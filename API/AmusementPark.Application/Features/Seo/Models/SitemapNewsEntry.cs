namespace AmusementPark.Application.Features.Seo.Models;

/// <summary>
/// Métadonnées Google News d'une URL d'article d'actualité, exposées
/// via l'extension news du sitemap.
/// </summary>
public sealed record SitemapNewsEntry(string PublicationName, string Language, DateTime PublicationDateUtc, string Title);
