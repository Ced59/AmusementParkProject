using AmusementPark.Application.Abstractions;
using AmusementPark.Application.Errors;
using AmusementPark.Application.Features.News.Commands;
using AmusementPark.Application.Features.News.Ports;
using AmusementPark.Application.Features.News.Results;
using AmusementPark.Application.Features.News.Services;
using AmusementPark.Core.Domain.News;
using AmusementPark.Core.Localization;

namespace AmusementPark.Application.Features.News.Handlers;

public sealed class UpsertNewsArticleCommandHandler : ICommandHandler<UpsertNewsArticleCommand, ApplicationResult<NewsArticleResult>>
{
    private readonly INewsArticleRepository newsArticleRepository;
    private readonly NewsArticleHydration hydration;
    private readonly NewsArticlePublicationValidator publicationValidator;

    public UpsertNewsArticleCommandHandler(
        INewsArticleRepository newsArticleRepository,
        NewsArticleHydration hydration,
        NewsArticlePublicationValidator? publicationValidator = null)
    {
        this.newsArticleRepository = newsArticleRepository;
        this.hydration = hydration;
        this.publicationValidator = publicationValidator ?? new NewsArticlePublicationValidator();
    }

    public async Task<ApplicationResult<NewsArticleResult>> HandleAsync(UpsertNewsArticleCommand command, CancellationToken cancellationToken = default)
    {
        ArgumentNullException.ThrowIfNull(command);
        ArgumentNullException.ThrowIfNull(command.Article);

        NewsArticle article = command.Article;

        ApplicationError? slugConflict = await this.FindSlugConflictAsync(article, cancellationToken);
        if (slugConflict is not null)
        {
            return ApplicationResult<NewsArticleResult>.Failure(slugConflict);
        }

        NewsArticle saved;
        if (string.IsNullOrWhiteSpace(article.Id))
        {
            article.Status = NewsArticleStatus.Draft;
            article.PublishedAtUtc = null;
            saved = await this.newsArticleRepository.CreateAsync(article, cancellationToken);
        }
        else
        {
            NewsArticle? existing = await this.newsArticleRepository.GetByIdAsync(article.Id, cancellationToken);
            if (existing is null)
            {
                return ApplicationResult<NewsArticleResult>.Failure(NewsApplicationErrors.ArticleIdNotFound());
            }

            // Le statut et la date de publication ne changent que par
            // les commandes dédiées Publish / Retract.
            article.Status = existing.Status;
            article.PublishedAtUtc = existing.PublishedAtUtc;
            article.CreatedAtUtc = existing.CreatedAtUtc;

            // Un article déjà publié reste soumis en permanence aux
            // règles d'éligibilité du domaine : un remplacement de
            // contenu qui les violerait (sources, auteur, traductions
            // ou slugs retirés) est refusé avant persistance, comme le
            // ferait la commande Publish. Pour éditer librement un
            // contenu incomplet, il faut d'abord le rétracter.
            if (existing.Status == NewsArticleStatus.Published)
            {
                IReadOnlyCollection<string> problems = this.publicationValidator.Validate(article);
                if (problems.Count > 0)
                {
                    return ApplicationResult<NewsArticleResult>.Failure(NewsApplicationErrors.PublicationValidationFailed(problems));
                }
            }
            NewsArticle? updated = await this.newsArticleRepository.UpdateAsync(article, cancellationToken);
            if (updated is null)
            {
                return ApplicationResult<NewsArticleResult>.Failure(NewsApplicationErrors.ArticleIdNotFound());
            }

            saved = updated;
        }

        IReadOnlyCollection<NewsArticleResult> hydrated = await this.hydration.HydrateAsync(new[] { saved }, cancellationToken);
        return ApplicationResult<NewsArticleResult>.Success(hydrated.Single());
    }

    private async Task<ApplicationError?> FindSlugConflictAsync(NewsArticle article, CancellationToken cancellationToken)
    {
        foreach (LocalizedText slug in article.Slugs)
        {
            if (string.IsNullOrWhiteSpace(slug.Value))
            {
                continue;
            }

            NewsArticle? other = await this.newsArticleRepository.GetBySlugAsync(slug.Value.Trim(), cancellationToken);
            if (other is not null && !string.Equals(other.Id, article.Id, StringComparison.OrdinalIgnoreCase))
            {
                return NewsApplicationErrors.SlugConflict(slug.LanguageCode);
            }
        }

        return null;
    }
}
