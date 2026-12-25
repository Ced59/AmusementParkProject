using MongoDB.Bson.Serialization.Attributes;

namespace AmusementPark.Infrastructure.Persistence.Mongo.Documents.ParkOpeningHours;

[BsonIgnoreExtraElements]
public sealed class ParkOpeningHoursExpiredDigestParkDocument
{
    [BsonElement("parkId")]
    public string ParkId { get; set; } = string.Empty;

    [BsonElement("parkName")]
    public string ParkName { get; set; } = string.Empty;

    [BsonElement("countryCode")]
    public string? CountryCode { get; set; }

    [BsonElement("lastDate")]
    public string LastDate { get; set; } = string.Empty;

    [BsonElement("coverageEndDate")]
    public string CoverageEndDate { get; set; } = string.Empty;

    [BsonElement("daysSinceCoverageEnded")]
    public int DaysSinceCoverageEnded { get; set; }

    [BsonElement("lastVerifiedAtUtc")]
    public DateTime? LastVerifiedAtUtc { get; set; }
}
