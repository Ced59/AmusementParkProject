using AmusementPark.Application.Abstractions;
using AmusementPark.Application.Errors;
using AmusementPark.Application.Features.News.Commands;
using AmusementPark.Application.Features.News.Ports;
using AmusementPark.Core.Domain.News;

namespace AmusementPark.Application.Features.News.Handlers;

public sealed class DeleteNewsArticleCommandHandler : ICommandHandler<DeleteNewsArticleCommand, ApplicationResult>
{
    private readonly INewsArticleRepository newsArticleRepository;

    public DeleteNewsArticleCommandHandler(INewsArticleRepository newsArticleRepository)
    {
        this.newsArticleRepository = newsArticleRepository;
    }

    public async Task<ApplicationResult> HandleAsync(DeleteNewsArticleCommand command, CancellationToken cancellationToken = default)
    {
        NewsArticle? article = await this.newsArticleRepository.GetByIdAsync(command.ArticleId, cancellationToken);
        if (article is null)
        {
            return ApplicationResult.Failure(NewsApplicationErrors.ArticleIdNotFound());
        }

        if (article.Status == NewsArticleStatus.Published)
        {
            return ApplicationResult.Failure(ApplicationError.Validation(
                "news.delete.published",
                "A published news article must be retracted before it can be deleted."));
        }

        bool deleted = await this.newsArticleRepository.DeleteAsync(command.ArticleId, cancellationToken);
        return deleted
            ? ApplicationResult.Success()
            : ApplicationResult.Failure(NewsApplicationErrors.ArticleIdNotFound());
    }
}
