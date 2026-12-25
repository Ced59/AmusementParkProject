using MongoDB.Bson.Serialization.Attributes;

namespace AmusementPark.Infrastructure.Persistence.Mongo.Documents.ParkOpeningHours;

public sealed class ParkOpeningHoursExpiredDigestMissingHoursParkDocument
{
    [BsonElement("parkId")]
    public string ParkId { get; set; } = string.Empty;

    [BsonElement("parkName")]
    public string ParkName { get; set; } = string.Empty;

    [BsonElement("countryCode")]
    public string? CountryCode { get; set; }

    [BsonElement("kind")]
    public string Kind { get; set; } = string.Empty;
}
