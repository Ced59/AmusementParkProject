using AmusementPark.Application.Common.Results;
using AmusementPark.Application.Features.Images.Contracts;
using AmusementPark.Application.Features.Images.Ports;
using AmusementPark.Application.Features.Seo.Models;
using AmusementPark.Application.Features.Seo.Ports;
using AmusementPark.Application.Features.SocialPublishing.Contracts;
using AmusementPark.Core.Domain.Images;

namespace AmusementPark.Application.Features.SocialPublishing.Services;

/// <summary>
/// Résout l'image d'une publication au format photo selon les mêmes règles
/// d'éligibilité que le brouillon social : image directement rattachée à la
/// cible, ou images publiques du propriétaire et de la catégorie de la
/// cible, image courante d'abord. L'URL publique produite est celle de
/// l'aperçu social (même adresse que l'image Open Graph forcée par
/// <c>?facebook-image=</c>), accessible sans authentification.
/// </summary>
public sealed class SocialPublicationImageResolver
{
    private const string SocialPreviewPathVersion = "social-preview-v2";
    private const int CandidatePageSize = 24;

    private readonly IImageRepository imageRepository;
    private readonly IPublicSeoContextProvider publicSeoContextProvider;

    public SocialPublicationImageResolver(
        IImageRepository imageRepository,
        IPublicSeoContextProvider publicSeoContextProvider)
    {
        this.imageRepository = imageRepository;
        this.publicSeoContextProvider = publicSeoContextProvider;
    }

    /// <summary>
    /// Résout l'image demandée quand <paramref name="requestedImageId"/> est
    /// fourni (elle doit être éligible pour la cible), sinon l'image
    /// courante de la cible. Renvoie <c>null</c> quand aucune image
    /// éligible n'existe ou quand l'image demandée n'est pas éligible :
    /// l'appelant transforme ce résultat en échec explicite.
    /// </summary>
    public async Task<ResolvedSocialPublicationImage?> ResolveAsync(
        ImageOwnerType? imageOwnerType,
        string? imageOwnerId,
        ImageCategory? imageCategory,
        string? directImageId,
        string? requestedImageId,
        CancellationToken cancellationToken)
    {
        string? normalizedRequestedImageId = NormalizeOptional(requestedImageId);
        if (normalizedRequestedImageId is not null)
        {
            Image? requestedImage = await this.imageRepository.GetByIdAsync(normalizedRequestedImageId, cancellationToken);
            return requestedImage is not null
                && IsEligibleImage(imageOwnerType, imageOwnerId, imageCategory, directImageId, requestedImage)
                    ? await this.BuildResolvedImageAsync(requestedImage, imageOwnerType, imageOwnerId, imageCategory, cancellationToken)
                    : null;
        }

        if (!string.IsNullOrWhiteSpace(directImageId))
        {
            Image? directImage = await this.imageRepository.GetByIdAsync(directImageId, cancellationToken);
            return directImage is not null
                && IsEligibleImage(imageOwnerType, imageOwnerId, imageCategory, directImageId, directImage)
                    ? await this.BuildResolvedImageAsync(directImage, imageOwnerType, imageOwnerId, imageCategory, cancellationToken)
                    : null;
        }

        if (imageOwnerType is null || imageOwnerId is null || imageCategory is null)
        {
            return null;
        }

        PagedResult<Image> ownerImages = await this.imageRepository.GetPageAsync(
            1,
            CandidatePageSize,
            new ImageSearchCriteria(
                Category: imageCategory.Value,
                OwnerType: imageOwnerType.Value,
                OwnerId: imageOwnerId,
                IsPublished: true,
                SortBy: "updated",
                SortDirection: "desc"),
            cancellationToken);
        List<Image> eligibleImages = ownerImages.Items
            .Where(image => IsEligibleImage(imageOwnerType, imageOwnerId, imageCategory, directImageId, image))
            .ToList();
        Image? selectedImage = eligibleImages.FirstOrDefault(static image => image.IsCurrent)
            ?? eligibleImages.FirstOrDefault();
        return selectedImage is null
            ? null
            : await this.BuildResolvedImageAsync(selectedImage, imageOwnerType, imageOwnerId, imageCategory, cancellationToken);
    }

    /// <summary>
    /// Résout l'URL publique d'une image déjà choisie, par son identifiant
    /// seul (reprise d'une publication persistée, dont le propriétaire de
    /// l'image n'est plus connu de l'appelant). L'image doit être publiée ;
    /// sans les informations de propriétaire, l'URL produite ne porte pas
    /// les paramètres de garde <c>expected*</c> de l'aperçu social.
    /// </summary>
    public async Task<ResolvedSocialPublicationImage?> ResolveByImageIdAsync(
        string imageId,
        CancellationToken cancellationToken)
    {
        string? normalizedImageId = NormalizeOptional(imageId);
        if (normalizedImageId is null)
        {
            return null;
        }

        Image? image = await this.imageRepository.GetByIdAsync(normalizedImageId, cancellationToken);
        return image is not null && image.IsPublished && !string.IsNullOrWhiteSpace(image.Id)
            ? await this.BuildResolvedImageAsync(image, null, null, null, cancellationToken)
            : null;
    }

    private async Task<ResolvedSocialPublicationImage> BuildResolvedImageAsync(
        Image image,
        ImageOwnerType? imageOwnerType,
        string? imageOwnerId,
        ImageCategory? imageCategory,
        CancellationToken cancellationToken)
    {
        PublicSeoContext context = await this.publicSeoContextProvider.GetAsync(cancellationToken);
        string baseUrl = context.PublicBaseUrl.TrimEnd('/');
        string publicUrl = $"{baseUrl}/api/images/binary/{Uri.EscapeDataString(image.Id!)}/{SocialPreviewPathVersion}";
        string? expectedOwnerType = ToWireName(imageOwnerType);
        string? expectedCategory = ToWireName(imageCategory);
        if (expectedOwnerType is not null && expectedCategory is not null && !string.IsNullOrWhiteSpace(imageOwnerId))
        {
            publicUrl += $"?expectedOwnerType={expectedOwnerType}"
                + $"&expectedOwnerId={Uri.EscapeDataString(imageOwnerId)}"
                + $"&expectedCategory={expectedCategory}";
        }

        return new ResolvedSocialPublicationImage(image.Id!, publicUrl);
    }

    private static bool IsEligibleImage(
        ImageOwnerType? imageOwnerType,
        string? imageOwnerId,
        ImageCategory? imageCategory,
        string? directImageId,
        Image image)
    {
        if (!string.IsNullOrWhiteSpace(directImageId))
        {
            return image.IsPublished
                && string.Equals(image.Id, directImageId, StringComparison.Ordinal);
        }

        return imageOwnerType is not null
            && imageOwnerId is not null
            && imageCategory is not null
            && image.IsPublished
            && !string.IsNullOrWhiteSpace(image.Id)
            && image.OwnerType == imageOwnerType.Value
            && string.Equals(image.OwnerId, imageOwnerId, StringComparison.Ordinal)
            && image.Category == imageCategory.Value;
    }

    private static string? ToWireName(ImageOwnerType? ownerType)
    {
        return ownerType switch
        {
            ImageOwnerType.Park => "PARK",
            ImageOwnerType.ParkItem => "PARK_ITEM",
            _ => null,
        };
    }

    private static string? ToWireName(ImageCategory? category)
    {
        return category switch
        {
            ImageCategory.Park => "PARK",
            ImageCategory.ParkItem => "PARK_ITEM",
            _ => null,
        };
    }

    private static string? NormalizeOptional(string? value)
    {
        string? normalized = value?.Trim();
        return string.IsNullOrWhiteSpace(normalized) ? null : normalized;
    }
}
