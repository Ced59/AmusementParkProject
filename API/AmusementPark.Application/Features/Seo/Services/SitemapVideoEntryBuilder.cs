using AmusementPark.Application.Features.Seo.Models;
using AmusementPark.Core.Domain.Videos;
using AmusementPark.Core.Localization;

namespace AmusementPark.Application.Features.Seo.Services;

/// <summary>
/// Construit l'entrée de l'extension vidéo du sitemap pour une vidéo
/// publiée, dans la langue exacte de la page qui l'héberge. Google exige
/// une miniature, un titre, une description et au moins une adresse de
/// lecture (player ou contenu) : la vidéo n'est exposée que si chacune de
/// ces données existe réellement. La description doit exister dans la
/// langue demandée (textes localisés de la vidéo) ; le titre localisé est
/// préféré et le titre principal de la vidéo sert de repli, comme sur les
/// pages publiques. La miniature suit la même résolution que le JSON-LD
/// des pages vidéo : image de vignette importée (binaire public interne)
/// d'abord, URL de miniature absolue du fournisseur ensuite. Les textes
/// sont tronqués aux limites documentées par Google (titre 100
/// caractères, description 2048 caractères).
/// </summary>
public static class SitemapVideoEntryBuilder
{
    internal const int MaxTitleLength = 100;

    internal const int MaxDescriptionLength = 2048;

    public static SitemapVideoEntry? Build(Video video, string language)
    {
        ArgumentNullException.ThrowIfNull(video);

        if (!video.IsPublished || string.IsNullOrWhiteSpace(video.Id))
        {
            return null;
        }

        string normalizedLanguage = NormalizeLanguageCode(language);
        string? description = ResolveLocalizedText(video.Descriptions, normalizedLanguage);
        if (description is null)
        {
            return null;
        }

        string? title = ResolveLocalizedText(video.Titles, normalizedLanguage)
            ?? (string.IsNullOrWhiteSpace(video.Title) ? null : video.Title.Trim());
        if (title is null)
        {
            return null;
        }

        string? thumbnailLocation = ResolveThumbnailLocation(video);
        if (thumbnailLocation is null)
        {
            return null;
        }

        string? playerLocation = NormalizeAbsoluteHttpUrl(video.EmbedUrl);
        string? contentLocation = NormalizeAbsoluteHttpUrl(video.CanonicalUrl)
            ?? NormalizeAbsoluteHttpUrl(video.OriginalUrl);
        if (playerLocation is null && contentLocation is null)
        {
            return null;
        }

        int? durationSeconds = null;
        if (video.Duration.HasValue && video.Duration.Value > TimeSpan.Zero)
        {
            durationSeconds = (int)Math.Round(video.Duration.Value.TotalSeconds);
        }

        return new SitemapVideoEntry(
            thumbnailLocation,
            Truncate(title, MaxTitleLength),
            Truncate(description, MaxDescriptionLength),
            playerLocation,
            contentLocation,
            durationSeconds,
            video.PublishedAtUtc ?? video.CreatedAtUtc);
    }

    private static string? ResolveThumbnailLocation(Video video)
    {
        if (!string.IsNullOrWhiteSpace(video.ThumbnailImageId))
        {
            return $"/api/images/binary/{Uri.EscapeDataString(video.ThumbnailImageId.Trim())}";
        }

        return NormalizeAbsoluteHttpUrl(video.ThumbnailUrl);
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

    private static string? NormalizeAbsoluteHttpUrl(string? url)
    {
        if (string.IsNullOrWhiteSpace(url))
        {
            return null;
        }

        string value = url.Trim();
        return Uri.TryCreate(value, UriKind.Absolute, out Uri? uri) &&
               (uri.Scheme == Uri.UriSchemeHttp || uri.Scheme == Uri.UriSchemeHttps)
            ? value
            : null;
    }

    private static string Truncate(string value, int maxLength)
    {
        return value.Length <= maxLength ? value : value[..maxLength].TrimEnd();
    }

    private static string NormalizeLanguageCode(string? languageCode)
    {
        string normalizedLanguageCode = languageCode?.Trim().ToLowerInvariant() ?? string.Empty;
        return normalizedLanguageCode.Length >= 2 ? normalizedLanguageCode[..2] : normalizedLanguageCode;
    }
}
