using AmusementPark.Infrastructure.Persistence.Mongo.Documents.ParkOpeningHours;
using MongoDB.Bson;
using MongoDB.Bson.Serialization;
using Xunit;

namespace AmusementPark.Infrastructure.Tests.Persistence.Mongo.Documents;

public sealed class ParkOpeningHoursExpiredDigestDocumentTests
{
    [Fact]
    public void DigestDocument_ShouldRoundTripThroughBson()
    {
        ParkOpeningHoursExpiredDigestDocument source = new ParkOpeningHoursExpiredDigestDocument
        {
            SentAtUtc = new DateTime(2026, 12, 21, 8, 0, 0, DateTimeKind.Utc),
            ParkCount = 1,
            Parks = new List<ParkOpeningHoursExpiredDigestParkDocument>
            {
                new ParkOpeningHoursExpiredDigestParkDocument
                {
                    ParkId = "park-1",
                    ParkName = "Parc Exemple",
                    CountryCode = "FR",
                    LastDate = "2026-12-20",
                    CoverageEndDate = "2026-12-20",
                    DaysSinceCoverageEnded = 1,
                    LastVerifiedAtUtc = new DateTime(2026, 11, 2, 10, 0, 0, DateTimeKind.Utc),
                },
            },
        };

        BsonDocument bson = source.ToBsonDocument();
        ParkOpeningHoursExpiredDigestDocument roundTripped = BsonSerializer.Deserialize<ParkOpeningHoursExpiredDigestDocument>(bson);

        Assert.Equal(source.SentAtUtc, roundTripped.SentAtUtc);
        Assert.Equal(1, roundTripped.ParkCount);
        ParkOpeningHoursExpiredDigestParkDocument park = Assert.Single(roundTripped.Parks);
        Assert.Equal("park-1", park.ParkId);
        Assert.Equal("Parc Exemple", park.ParkName);
        Assert.Equal("FR", park.CountryCode);
        Assert.Equal("2026-12-20", park.LastDate);
        Assert.Equal("2026-12-20", park.CoverageEndDate);
        Assert.Equal(1, park.DaysSinceCoverageEnded);
        Assert.Equal(source.Parks[0].LastVerifiedAtUtc, park.LastVerifiedAtUtc);
    }
}
