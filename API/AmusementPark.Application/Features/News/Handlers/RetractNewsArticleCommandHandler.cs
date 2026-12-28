using AmusementPark.Application.Abstractions;
using AmusementPark.Application.Errors;
using AmusementPark.Application.Features.News.Commands;
using AmusementPark.Application.Features.News.Ports;
using AmusementPark.Application.Features.News.Results;
using AmusementPark.Application.Features.News.Services;
using AmusementPark.Core.Domain.News;

namespace AmusementPark.Application.Features.News.Handlers;

public sealed class RetractNewsArticleCommandHandler : ICommandHandler<RetractNewsArticleCommand, ApplicationResult<NewsArticleResult>>
{
    private readonly INewsArticleRepository newsArticleRepository;
    private readonly NewsArticleHydration hydration;

    public RetractNewsArticleCommandHandler(INewsArticleRepository newsArticleRepository, NewsArticleHydration hydration)
    {
        this.newsArticleRepository = newsArticleRepository;
        this.hydration = hydration;
    }

    public async Task<ApplicationResult<NewsArticleResult>> HandleAsync(RetractNewsArticleCommand command, CancellationToken cancellationToken = default)
    {
        NewsArticle? article = await this.newsArticleRepository.GetByIdAsync(command.ArticleId, cancellationToken);
        if (article is null)
        {
            return ApplicationResult<NewsArticleResult>.Failure(NewsApplicationErrors.ArticleIdNotFound());
        }

        article.Status = NewsArticleStatus.Retracted;
        NewsArticle? saved = await this.newsArticleRepository.UpdateAsync(article, cancellationToken);
        if (saved is null)
        {
            return ApplicationResult<NewsArticleResult>.Failure(NewsApplicationErrors.ArticleIdNotFound());
        }

        IReadOnlyCollection<NewsArticleResult> hydrated = await this.hydration.HydrateAsync(new[] { saved }, cancellationToken);
        return ApplicationResult<NewsArticleResult>.Success(hydrated.Single());
    }
}
