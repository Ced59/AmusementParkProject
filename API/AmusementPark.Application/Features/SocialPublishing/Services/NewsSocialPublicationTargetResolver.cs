using AmusementPark.Application.Features.News.Ports;
using AmusementPark.Application.Features.SocialPublishing.Contracts;
using AmusementPark.Core.Domain.News;

namespace AmusementPark.Application.Features.SocialPublishing.Services;

/// <summary>
/// Résout une URL publique d'article d'actualité autonome
/// (/{langue}/actualites/{slug}) en cible de publication sociale.
/// Seuls les articles publiés sont éligibles, et le slug doit être
/// celui de la langue de l'URL. L'image éligible est l'image
/// principale de l'article, et elle seule.
/// </summary>
public sealed class NewsSocialPublicationTargetResolver
{
    private readonly INewsArticleRepository newsArticleRepository;

    public NewsSocialPublicationTargetResolver(INewsArticleRepository newsArticleRepository)
    {
        this.newsArticleRepository = newsArticleRepository;
    }

    internal async Task<ResolvedSocialPublicationTarget?> ResolveAsync(
        Uri normalizedUrl,
        IReadOnlyList<string> segments,
        CancellationToken cancellationToken)
    {
        if (segments.Count != 3
            || !string.Equals(segments[1], "actualites", StringComparison.OrdinalIgnoreCase)
            || string.IsNullOrWhiteSpace(segments[2]))
        {
            return null;
        }

        string languageCode = segments[0].Trim().ToLowerInvariant();
        string slug = segments[2].Trim();
        NewsArticle? article = await this.newsArticleRepository.GetPublishedBySlugAsync(slug, cancellationToken);
        if (article is null
            || !string.Equals(article.GetSlug(languageCode), slug, StringComparison.OrdinalIgnoreCase))
        {
            return null;
        }

        string fallback = slug.Replace('-', ' ');
        return new ResolvedSocialPublicationTarget(
            normalizedUrl,
            SocialPublicationTargetKind.NewsArticle,
            SocialPublicationLocalizedTextResolver.Resolve(article.Titles, "fr", fallback),
            SocialPublicationLocalizedTextResolver.Resolve(article.Titles, "en", fallback),
            null,
            null,
            null,
            null)
        {
            DirectImageId = string.IsNullOrWhiteSpace(article.HeroImageId) ? null : article.HeroImageId,
        };
    }
}
