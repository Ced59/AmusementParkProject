using AmusementPark.Core.Domain.News;
using AmusementPark.Core.Localization;
using AmusementPark.Infrastructure.Persistence.Mongo.Documents.News;
using AmusementPark.Infrastructure.Persistence.Mongo.Mappers;
using Xunit;

namespace AmusementPark.Infrastructure.Tests.Persistence.Mongo.Mappers;

public sealed class NewsMongoMapperTests
{
    [Fact]
    public void RoundTrip_PreservesArticleFields()
    {
        NewsArticle article = new NewsArticle
        {
            Id = "article-1",
            Status = NewsArticleStatus.Published,
            Category = NewsArticleCategory.Safety,
            Slugs = new List<LocalizedText> { new LocalizedText("fr", "grande-motte") },
            Titles = new List<LocalizedText> { new LocalizedText("fr", "Titre") },
            Standfirsts = new List<LocalizedText> { new LocalizedText("fr", "Chapô") },
            MetaDescriptions = new List<LocalizedText> { new LocalizedText("fr", "Meta") },
            Blocks = new List<NewsArticleBlock>
            {
                new NewsArticleBlock
                {
                    Id = "block-1",
                    Type = NewsArticleBlockType.Paragraph,
                    SortOrder = 0,
                    Texts = new List<LocalizedText> { new LocalizedText("fr", "Corps") },
                },
            },
            AuthorName = "Rédaction Amusement Parks Fun",
            EventDateUtc = new DateTime(2026, 12, 27, 11, 30, 0, DateTimeKind.Utc),
            PublishedAtUtc = new DateTime(2026, 12, 28, 7, 0, 0, DateTimeKind.Utc),
            Place = new NewsArticlePlace { Name = "Village des enfants", City = "La Grande-Motte", Country = "France" },
            Sources = new List<NewsArticleSource>
            {
                new NewsArticleSource { Title = "Source", Publisher = "Parquet", Url = "https://example.test" },
            },
            HeroImageCredit = "LGMArtPhoto, CC BY-SA 4.0",
            HeroImageIsIllustration = true,
            LinkedParkIds = new List<string> { "park-1" },
        };

        NewsArticleDocument document = article.ToDocument();
        NewsArticle roundTripped = document.ToDomain();

        Assert.Equal(article.Id, roundTripped.Id);
        Assert.Equal(NewsArticleStatus.Published, roundTripped.Status);
        Assert.Equal(NewsArticleCategory.Safety, roundTripped.Category);
        Assert.Equal("grande-motte", roundTripped.GetSlug("fr"));
        Assert.Equal("Titre", roundTripped.Titles.Single().Value);
        Assert.Equal("Corps", roundTripped.Blocks.Single().Texts.Single().Value);
        Assert.Equal("La Grande-Motte", roundTripped.Place?.City);
        Assert.Equal("Parquet", roundTripped.Sources.Single().Publisher);
        Assert.True(roundTripped.HeroImageIsIllustration);
        Assert.Equal("park-1", roundTripped.LinkedParkIds.Single());
        Assert.Equal(article.PublishedAtUtc, roundTripped.PublishedAtUtc);
    }
}
