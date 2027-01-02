namespace AmusementPark.Application.Features.SocialPublishing.Contracts;

/// <summary>
/// Image résolue pour une publication au format photo : identifiant de
/// l'image du catalogue et URL publique que le réseau social peut aller
/// chercher (même URL que l'aperçu Open Graph de la page).
/// </summary>
public sealed record ResolvedSocialPublicationImage(
    string ImageId,
    string PublicUrl);
