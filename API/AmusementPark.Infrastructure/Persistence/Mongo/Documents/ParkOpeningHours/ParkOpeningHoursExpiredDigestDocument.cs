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

    /// <summary>
    /// Parks of the "no dated hours" section. The mere presence of this element is the
    /// schema marker of the 6.2.1 perimeter fix: documents written by 6.2.0 do not
    /// carry it at all, while every send since the fix writes it, even when empty.
    /// </summary>
    [BsonElement("parksWithoutDatedHours")]
    public List<ParkOpeningHoursExpiredDigestMissingHoursParkDocument> ParksWithoutDatedHours { get; set; } = new List<ParkOpeningHoursExpiredDigestMissingHoursParkDocument>();
}
