using AmusementPark.Application.Features.News.Services;
using AmusementPark.Core.Domain.News;
using Xunit;

namespace AmusementPark.Application.Tests.Features.News.Services;

public sealed class NewsArticlePublicationValidatorTests
{
    [Fact]
    public void Validate_CompleteArticle_ReturnsNoProblem()
    {
        NewsArticle article = NewsArticleTestData.CreateCompleteArticle("1", "complete");

        NewsArticlePublicationValidator validator = new NewsArticlePublicationValidator();
        IReadOnlyCollection<string> problems = validator.Validate(article);

        Assert.Empty(problems);
    }

    [Fact]
    public void Validate_MissingLanguageAndSource_ReportsBoth()
    {
        NewsArticle article = NewsArticleTestData.CreateCompleteArticle("1", "incomplete");
        article.Standfirsts.RemoveAll(text => text.LanguageCode == "de");
        article.Sources.Clear();

        NewsArticlePublicationValidator validator = new NewsArticlePublicationValidator();
        IReadOnlyCollection<string> problems = validator.Validate(article);

        Assert.Contains(problems, problem => problem.Contains("'de'"));
        Assert.Contains(problems, problem => problem.Contains("source"));
    }

    [Fact]
    public void Validate_MissingAuthor_IsReported()
    {
        NewsArticle article = NewsArticleTestData.CreateCompleteArticle("1", "no-author");
        article.AuthorName = " ";

        NewsArticlePublicationValidator validator = new NewsArticlePublicationValidator();
        IReadOnlyCollection<string> problems = validator.Validate(article);

        Assert.Contains(problems, problem => problem.Contains("author"));
    }
}
