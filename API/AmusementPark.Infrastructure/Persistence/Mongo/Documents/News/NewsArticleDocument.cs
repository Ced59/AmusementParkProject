using AmusementPark.Core.Domain.News;
using AmusementPark.Infrastructure.Persistence.Mongo.Documents.Common;
using MongoDB.Bson;
using MongoDB.Bson.Serialization.Attributes;

namespace AmusementPark.Infrastructure.Persistence.Mongo.Documents.News;

[BsonIgnoreExtraElements]
public sealed class NewsArticleDocument : MongoDocumentBase
{
    [BsonElement("status")]
    [BsonRepresentation(BsonType.String)]
    public NewsArticleStatus Status { get; set; }

    [BsonElement("category")]
    [BsonRepresentation(BsonType.String)]
    public NewsArticleCategory Category { get; set; }

    [BsonElement("slugs")]
    public List<LocalizedTextDocument> Slugs { get; set; } = new();

    [BsonElement("titles")]
    public List<LocalizedTextDocument> Titles { get; set; } = new();

    [BsonElement("standfirsts")]
    public List<LocalizedTextDocument> Standfirsts { get; set; } = new();

    [BsonElement("blocks")]
    public List<NewsArticleBlockDocument> Blocks { get; set; } = new();

    [BsonElement("metaDescriptions")]
    public List<LocalizedTextDocument> MetaDescriptions { get; set; } = new();

    [BsonElement("authorName")]
    public string AuthorName { get; set; } = string.Empty;

    [BsonElement("authorId")]
    [BsonIgnoreIfNull]
    public string? AuthorId { get; set; }

    [BsonElement("eventDateUtc")]
    public DateTime EventDateUtc { get; set; }

    [BsonElement("publishedAtUtc")]
    [BsonIgnoreIfNull]
    public DateTime? PublishedAtUtc { get; set; }

    [BsonElement("place")]
    [BsonIgnoreIfNull]
    public NewsArticlePlaceDocument? Place { get; set; }

    [BsonElement("sources")]
    public List<NewsArticleSourceDocument> Sources { get; set; } = new();

    [BsonElement("heroImageId")]
    [BsonIgnoreIfNull]
    public string? HeroImageId { get; set; }

    [BsonElement("heroImageCredit")]
    [BsonIgnoreIfNull]
    public string? HeroImageCredit { get; set; }

    [BsonElement("heroImageIsIllustration")]
    public bool HeroImageIsIllustration { get; set; }

    [BsonElement("linkedParkIds")]
    public List<string> LinkedParkIds { get; set; } = new();

    [BsonElement("linkedParkItemIds")]
    public List<string> LinkedParkItemIds { get; set; } = new();
}
