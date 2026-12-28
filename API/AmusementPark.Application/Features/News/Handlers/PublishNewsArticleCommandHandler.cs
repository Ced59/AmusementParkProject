using AmusementPark.Application.Abstractions;
using AmusementPark.Application.Errors;
using AmusementPark.Application.Features.News.Commands;
using AmusementPark.Application.Features.News.Ports;
using AmusementPark.Application.Features.News.Results;
using AmusementPark.Application.Features.News.Services;
using AmusementPark.Core.Domain.News;

namespace AmusementPark.Application.Features.News.Handlers;

public sealed class PublishNewsArticleCommandHandler : ICommandHandler<PublishNewsArticleCommand, ApplicationResult<NewsArticleResult>>
{
    private readonly INewsArticleRepository newsArticleRepository;
    private readonly NewsArticlePublicationValidator publicationValidator;
    private readonly NewsArticleHydration hydration;

    public PublishNewsArticleCommandHandler(
        INewsArticleRepository newsArticleRepository,
        NewsArticlePublicationValidator publicationValidator,
        NewsArticleHydration hydration)
    {
        this.newsArticleRepository = newsArticleRepository;
        this.publicationValidator = publicationValidator;
        this.hydration = hydration;
    }

    public async Task<ApplicationResult<NewsArticleResult>> HandleAsync(PublishNewsArticleCommand command, CancellationToken cancellationToken = default)
    {
        NewsArticle? article = await this.newsArticleRepository.GetByIdAsync(command.ArticleId, cancellationToken);
        if (article is null)
        {
            return ApplicationResult<NewsArticleResult>.Failure(NewsApplicationErrors.ArticleIdNotFound());
        }

        IReadOnlyCollection<string> problems = this.publicationValidator.Validate(article);
        if (problems.Count > 0)
        {
            return ApplicationResult<NewsArticleResult>.Failure(NewsApplicationErrors.PublicationValidationFailed(problems));
        }

        article.Status = NewsArticleStatus.Published;
        if (!article.PublishedAtUtc.HasValue)
        {
            article.PublishedAtUtc = DateTime.UtcNow;
        }

        NewsArticle? saved = await this.newsArticleRepository.UpdateAsync(article, cancellationToken);
        if (saved is null)
        {
            return ApplicationResult<NewsArticleResult>.Failure(NewsApplicationErrors.ArticleIdNotFound());
        }

        IReadOnlyCollection<NewsArticleResult> hydrated = await this.hydration.HydrateAsync(new[] { saved }, cancellationToken);
        return ApplicationResult<NewsArticleResult>.Success(hydrated.Single());
    }
}
