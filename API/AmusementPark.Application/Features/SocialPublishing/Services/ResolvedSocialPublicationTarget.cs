using AmusementPark.Application.Features.SocialPublishing.Contracts;
using AmusementPark.Core.Domain.Images;
using AmusementPark.Core.Domain.Parks;

namespace AmusementPark.Application.Features.SocialPublishing.Services;

internal sealed record ResolvedSocialPublicationTarget(
    Uri Url,
    SocialPublicationTargetKind Kind,
    string FrenchName,
    string EnglishName,
    ImageOwnerType? ImageOwnerType,
    string? ImageOwnerId,
    ImageCategory? ImageCategory,
    Park? Park)
{
    /// <summary>
    /// Image directement rattachée à la cible (image principale d'un
    /// article d'actualité) quand la cible n'est pas un propriétaire
    /// d'images classique : c'est la seule image éligible au choix
    /// pour la publication sociale.
    /// </summary>
    public string? DirectImageId { get; init; }

    public string LanguageCode
    {
        get
        {
            return this.Url.AbsolutePath
                .Split('/', StringSplitOptions.RemoveEmptyEntries)
                .FirstOrDefault()
                ?.Trim()
                .ToLowerInvariant()
                ?? "fr";
        }
    }
}
