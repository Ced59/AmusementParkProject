using AmusementPark.Application.Features.Seo.Models;
using AmusementPark.Core.Domain.Images;
using AmusementPark.Core.Localization;

namespace AmusementPark.Application.Features.Seo.Services;

/// <summary>
/// Construit les entrées de l'extension image du sitemap à partir des images
/// publiées d'une page, dans la langue exacte de cette page. Seules les
/// données réelles sont exposées : la légende vient de la légende localisée,
/// à défaut du texte alternatif localisé ; le titre vient du texte
/// alternatif localisé lorsqu'il apporte une information distincte ; la
/// géolocalisation vient du point GPS de l'image. Le nom de fichier et la
/// description technique de l'image ne sont jamais utilisés comme texte.
/// </summary>
public static class SitemapImageEntryBuilder
{
    public static IReadOnlyCollection<SitemapImageEntry> Build(IReadOnlyCollection<Image> images, string language)
    {
        ArgumentNullException.ThrowIfNull(images);

        string normalizedLanguage = NormalizeLanguageCode(language);
        List<SitemapImageEntry> entries = new List<SitemapImageEntry>();
        HashSet<string> seenImageIds = new HashSet<string>(StringComparer.OrdinalIgnoreCase);
        foreach (Image image in images)
        {
            if (string.IsNullOrWhiteSpace(image.Id) || !image.IsPublished)
            {
                continue;
            }

            string imageId = image.Id.Trim();
            if (!seenImageIds.Add(imageId))
            {
                continue;
            }

            string? caption = ResolveLocalizedText(image.Captions, normalizedLanguage)
                ?? ResolveLocalizedText(image.AltTexts, normalizedLanguage);
            string? title = ResolveLocalizedText(image.AltTexts, normalizedLanguage);
            if (string.Equals(title, caption, StringComparison.Ordinal))
            {
                title = null;
            }

            double? latitude = null;
            double? longitude = null;
            if (image.GeoLocation is not null
                && !(Math.Abs(image.GeoLocation.Latitude) < double.Epsilon && Math.Abs(image.GeoLocation.Longitude) < double.Epsilon))
            {
                latitude = image.GeoLocation.Latitude;
                longitude = image.GeoLocation.Longitude;
            }

            entries.Add(new SitemapImageEntry(
                $"/api/images/binary/{Uri.EscapeDataString(imageId)}",
                caption,
                title,
                latitude,
                longitude));
        }

        return entries;
    }

    private static string? ResolveLocalizedText(IReadOnlyCollection<LocalizedText> texts, string normalizedLanguage)
    {
        foreach (LocalizedText text in texts)
        {
            if (string.IsNullOrWhiteSpace(text.Value))
            {
                continue;
            }

            if (string.Equals(NormalizeLanguageCode(text.LanguageCode), normalizedLanguage, StringComparison.Ordinal))
            {
                return text.Value.Trim();
            }
        }

        return null;
    }

    private static string NormalizeLanguageCode(string? languageCode)
    {
        string normalizedLanguageCode = languageCode?.Trim().ToLowerInvariant() ?? string.Empty;
        return normalizedLanguageCode.Length >= 2 ? normalizedLanguageCode[..2] : normalizedLanguageCode;
    }
}
