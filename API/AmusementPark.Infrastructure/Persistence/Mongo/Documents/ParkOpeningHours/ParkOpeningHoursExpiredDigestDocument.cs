using AmusementPark.Infrastructure.Persistence.Mongo.Documents.Common;
using MongoDB.Bson.Serialization.Attributes;

namespace AmusementPark.Infrastructure.Persistence.Mongo.Documents.ParkOpeningHours;

[BsonIgnoreExtraElements]
public sealed class ParkOpeningHoursExpiredDigestDocument : MongoDocumentBase
{
    [BsonElement("sentAtUtc")]
    public DateTime SentAtUtc { get; set; }

    [BsonElement("parkCount")]
    public int ParkCount { get; set; }

    [BsonElement("parks")]
    public List<ParkOpeningHoursExpiredDigestParkDocument> Parks { get; set; } = new List<ParkOpeningHoursExpiredDigestParkDocument>();
}
