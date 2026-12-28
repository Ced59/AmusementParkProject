using AmusementPark.Core.Localization;

namespace AmusementPark.Core.Domain.News;

/// <summary>
/// Règles métier de complétude exigées pour qu'un article d'actualité
/// puisse être publié : textes complets dans les huit langues
/// supportées (même format LocalizedText que le reste du graphe), au
/// moins un bloc de corps, au moins une source structurée complète, un
/// auteur affiché et la date du fait rapporté. Ces règles sont des
/// règles du domaine : elles vivent dans Core et les couches
/// d'orchestration les appliquent, sans les redéfinir.
/// </summary>
public static class NewsArticlePublicationPolicy
{
    public static readonly IReadOnlyCollection<string> SupportedLanguageCodes = new[]
    {
        "de", "en", "es", "fr", "it", "nl", "pl", "pt",
    };

    public static IReadOnlyCollection<string> ValidateEligibility(NewsArticle article)
    {
        ArgumentNullException.ThrowIfNull(article);

        List<string> problems = new List<string>();
        ValidateLocalizedTexts(article.Titles, "title", problems);
        ValidateLocalizedTexts(article.Standfirsts, "standfirst", problems);
        ValidateLocalizedTexts(article.MetaDescriptions, "meta description", problems);
        ValidateLocalizedTexts(article.Slugs, "slug", problems);

        if (article.Blocks.Count == 0)
        {
            problems.Add("The article body must contain at least one block.");
        }

        foreach (NewsArticleBlock block in article.Blocks)
        {
            if (block.Type == NewsArticleBlockType.Image)
            {
                continue;
            }

            ValidateLocalizedTexts(block.Texts, $"block '{block.Id}' text", problems);
        }

        if (string.IsNullOrWhiteSpace(article.AuthorName))
        {
            problems.Add("The article must carry a displayed author name.");
        }

        if (article.Sources.Count == 0)
        {
            problems.Add("The article must cite at least one structured source.");
        }

        foreach (NewsArticleSource source in article.Sources)
        {
            if (string.IsNullOrWhiteSpace(source.Title) || string.IsNullOrWhiteSpace(source.Url))
            {
                problems.Add("Every source must carry a title and a URL.");
                break;
            }
        }

        if (article.EventDateUtc == default)
        {
            problems.Add("The article must carry the date of the reported event.");
        }

        return problems;
    }

    private static void ValidateLocalizedTexts(IReadOnlyCollection<LocalizedText> texts, string fieldLabel, List<string> problems)
    {
        foreach (string languageCode in SupportedLanguageCodes)
        {
            LocalizedText? match = texts.FirstOrDefault(text => string.Equals(text.LanguageCode, languageCode, StringComparison.OrdinalIgnoreCase));
            if (match is null || string.IsNullOrWhiteSpace(match.Value))
            {
                problems.Add($"The {fieldLabel} is missing for language '{languageCode}'.");
            }
        }
    }
}
