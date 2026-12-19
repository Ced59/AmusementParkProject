namespace AmusementPark.Application.Features.Seo.Models;

/// <summary>
/// Image publique rattachée à une URL de sitemap via l'extension image
/// (<c>image:image</c>). Le chemin relatif pointe vers le binaire public de
/// l'image ; la légende, le titre et la géolocalisation ne sont renseignés
/// que lorsque la donnée réelle existe dans la langue de la page, jamais
/// remplis par défaut.
/// </summary>
/// <param name="RelativePath">Chemin public relatif de l'image, commençant par '/'.</param>
/// <param name="Caption">Légende localisée réelle, ou null si absente.</param>
/// <param name="Title">Titre localisé réel, ou null si absent ou identique à la légende.</param>
/// <param name="Latitude">Latitude réelle de la prise de vue, ou null.</param>
/// <param name="Longitude">Longitude réelle de la prise de vue, ou null.</param>
public sealed record SitemapImageEntry(
    string RelativePath,
    string? Caption = null,
    string? Title = null,
    double? Latitude = null,
    double? Longitude = null);
