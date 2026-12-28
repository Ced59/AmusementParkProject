using AmusementPark.Core.Domain.News;

namespace AmusementPark.Application.Features.News.Services;

/// <summary>
/// Applique la politique d'éligibilité à la publication définie par le
/// domaine (<see cref="NewsArticlePublicationPolicy"/>) : l'Application
/// orchestre, elle ne redéfinit pas les règles métier.
/// </summary>
public sealed class NewsArticlePublicationValidator
{
    public static readonly IReadOnlyCollection<string> SupportedLanguageCodes = NewsArticlePublicationPolicy.SupportedLanguageCodes;

    public IReadOnlyCollection<string> Validate(NewsArticle article)
    {
        return NewsArticlePublicationPolicy.ValidateEligibility(article);
    }
}
