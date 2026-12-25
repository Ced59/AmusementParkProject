using AmusementPark.Infrastructure.Persistence.Mongo.Documents.Common;
using MongoDB.Bson.Serialization.Attributes;

namespace AmusementPark.Infrastructure.Persistence.Mongo.Documents.ParkOpeningHours;

[BsonIgnoreExtraElements]
public sealed class ParkOpeningHoursExpiredDigestDocument : MongoDocumentBase
{
    /// <summary>
    /// Perimeter version of the recorded digest. Documents written before perimeter
    /// versioning existed carry no value in MongoDB and deserialize as version 1.
    /// </summary>
    [BsonElement("perimeterVersion")]
    public int PerimeterVersion { get; set; } = 1;

    [BsonElement("sentAtUtc")]
    public DateTime SentAtUtc { get; set; }

    [BsonElement("parkCount")]
    public int ParkCount { get; set; }

    [BsonElement("parks")]
    public List<ParkOpeningHoursExpiredDigestParkDocument> Parks { get; set; } = new List<ParkOpeningHoursExpiredDigestParkDocument>();

    [BsonElement("parksWithoutDatedHours")]
    public List<ParkOpeningHoursExpiredDigestMissingHoursParkDocument> ParksWithoutDatedHours { get; set; } = new List<ParkOpeningHoursExpiredDigestMissingHoursParkDocument>();
}
