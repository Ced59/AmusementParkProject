namespace AmusementPark.Application.Features.Seo.Models;

/// <summary>
/// Vidéo publique rattachée à une URL de sitemap via l'extension vidéo
/// (<c>video:video</c>). Tous les champs proviennent des données réelles de
/// la vidéo dans la langue de la page : le titre et la description sont les
/// textes localisés de cette langue, la miniature est l'image de vignette
/// importée ou, à défaut, l'URL de miniature absolue du fournisseur, et les
/// adresses de lecture sont l'URL d'intégration (player) et, seulement si
/// une URL stockée désigne un vrai fichier média, son adresse (contenu) ;
/// les pages de visionnage des fournisseurs ne sont jamais des adresses
/// de contenu. Aucun champ requis par Google n'est
/// rempli par défaut : une vidéo sans description localisée, sans miniature
/// ou sans adresse de lecture n'est jamais exposée.
/// </summary>
/// <param name="ThumbnailLocation">Chemin relatif commençant par '/' pour une miniature interne, ou URL absolue http(s) du fournisseur.</param>
/// <param name="Title">Titre localisé réel de la vidéo dans la langue de la page (100 caractères maximum, limite Google).</param>
/// <param name="Description">Description localisée réelle dans la langue de la page (2048 caractères maximum, limite Google).</param>
/// <param name="PlayerLocation">URL absolue du lecteur intégrable, ou null si absente.</param>
/// <param name="ContentLocation">URL absolue du vrai fichier média de la vidéo, ou null si aucune URL stockée n'en désigne un.</param>
/// <param name="DurationSeconds">Durée réelle en secondes, ou null si inconnue.</param>
/// <param name="PublicationDateUtc">Date de publication réelle, ou null si inconnue.</param>
public sealed record SitemapVideoEntry(
    string ThumbnailLocation,
    string Title,
    string Description,
    string? PlayerLocation = null,
    string? ContentLocation = null,
    int? DurationSeconds = null,
    DateTime? PublicationDateUtc = null);
