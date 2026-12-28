using AmusementPark.Application.Errors;

namespace AmusementPark.Application.Features.News;

internal static class NewsApplicationErrors
{
    public static ApplicationError ArticleNotFound()
    {
        return ApplicationError.NotFound("news.article.not-found", "No public news article is available for this slug.");
    }

    public static ApplicationError ArticleIdNotFound()
    {
        return ApplicationError.NotFound("news.article-id.not-found", "No news article exists for this identifier.");
    }

    public static ApplicationError SlugConflict(string languageCode)
    {
        return ApplicationError.Validation("news.slug.conflict", $"Another news article already uses this slug for language '{languageCode}'.");
    }

    public static ApplicationError PublicationValidationFailed(IReadOnlyCollection<string> problems)
    {
        return ApplicationError.Validation("news.publication.invalid", string.Join(" ", problems));
    }
}
