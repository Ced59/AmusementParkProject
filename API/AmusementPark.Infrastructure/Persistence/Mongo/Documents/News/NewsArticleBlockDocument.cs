using AmusementPark.Core.Domain.News;
using AmusementPark.Infrastructure.Persistence.Mongo.Documents.Common;
using MongoDB.Bson;
using MongoDB.Bson.Serialization.Attributes;

namespace AmusementPark.Infrastructure.Persistence.Mongo.Documents.News;

public sealed class NewsArticleBlockDocument
{
    [BsonElement("id")]
    public string Id { get; set; } = string.Empty;

    [BsonElement("type")]
    [BsonRepresentation(BsonType.String)]
    public NewsArticleBlockType Type { get; set; }

    [BsonElement("sortOrder")]
    public int SortOrder { get; set; }

    [BsonElement("headingLevel")]
    [BsonIgnoreIfNull]
    public int? HeadingLevel { get; set; }

    [BsonElement("texts")]
    public List<LocalizedTextDocument> Texts { get; set; } = new();

    [BsonElement("imageId")]
    [BsonIgnoreIfNull]
    public string? ImageId { get; set; }
}
