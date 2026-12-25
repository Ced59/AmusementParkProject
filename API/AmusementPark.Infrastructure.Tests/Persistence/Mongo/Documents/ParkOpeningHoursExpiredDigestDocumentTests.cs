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

    [Fact]
    public void DigestDocument_ShouldRoundTripParksWithoutDatedHours()
    {
        ParkOpeningHoursExpiredDigestDocument source = new ParkOpeningHoursExpiredDigestDocument
        {
            SentAtUtc = new DateTime(2026, 12, 25, 8, 0, 0, DateTimeKind.Utc),
            ParkCount = 0,
            Parks = new List<ParkOpeningHoursExpiredDigestParkDocument>(),
            ParksWithoutDatedHours = new List<ParkOpeningHoursExpiredDigestMissingHoursParkDocument>
            {
                new ParkOpeningHoursExpiredDigestMissingHoursParkDocument
                {
                    ParkId = "park-2",
                    ParkName = "Koaland",
                    CountryCode = "FR",
                    Kind = "WeeklyRulesOnly",
                },
                new ParkOpeningHoursExpiredDigestMissingHoursParkDocument
                {
                    ParkId = "park-3",
                    ParkName = "Pokeyland",
                    CountryCode = "FR",
                    Kind = "None",
                },
            },
        };

        BsonDocument bson = source.ToBsonDocument();
        ParkOpeningHoursExpiredDigestDocument roundTripped = BsonSerializer.Deserialize<ParkOpeningHoursExpiredDigestDocument>(bson);

        Assert.Equal(2, roundTripped.ParksWithoutDatedHours.Count);
        Assert.Equal("park-2", roundTripped.ParksWithoutDatedHours[0].ParkId);
        Assert.Equal("Koaland", roundTripped.ParksWithoutDatedHours[0].ParkName);
        Assert.Equal("FR", roundTripped.ParksWithoutDatedHours[0].CountryCode);
        Assert.Equal("WeeklyRulesOnly", roundTripped.ParksWithoutDatedHours[0].Kind);
        Assert.Equal("None", roundTripped.ParksWithoutDatedHours[1].Kind);
    }

    [Fact]
    public void DigestDocument_WhenSectionIsEmpty_ShouldStillSerializeTheSchemaMarker()
    {
        ParkOpeningHoursExpiredDigestDocument source = new ParkOpeningHoursExpiredDigestDocument
        {
            SentAtUtc = new DateTime(2026, 12, 25, 8, 0, 0, DateTimeKind.Utc),
            ParkCount = 0,
            Parks = new List<ParkOpeningHoursExpiredDigestParkDocument>(),
            ParksWithoutDatedHours = new List<ParkOpeningHoursExpiredDigestMissingHoursParkDocument>(),
        };

        BsonDocument bson = source.ToBsonDocument();

        Assert.True(bson.Contains("parksWithoutDatedHours"));
    }

    [Fact]
    public void DigestDocument_WhenWrittenBeforeTheParksWithoutDatedHoursSection_ShouldDeserializeWithAnEmptySection()
    {
        ParkOpeningHoursExpiredDigestDocument source = new ParkOpeningHoursExpiredDigestDocument
        {
            SentAtUtc = new DateTime(2026, 12, 25, 8, 0, 0, DateTimeKind.Utc),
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
                    DaysSinceCoverageEnded = 5,
                },
            },
            ParksWithoutDatedHours = new List<ParkOpeningHoursExpiredDigestMissingHoursParkDocument>
            {
                new ParkOpeningHoursExpiredDigestMissingHoursParkDocument
                {
                    ParkId = "park-2",
                    ParkName = "Parc Hebdo",
                    CountryCode = "FR",
                    Kind = "WeeklyRulesOnly",
                },
            },
        };

        BsonDocument bson = source.ToBsonDocument();
        bson.Remove("parksWithoutDatedHours");
        ParkOpeningHoursExpiredDigestDocument legacy = BsonSerializer.Deserialize<ParkOpeningHoursExpiredDigestDocument>(bson);

        Assert.Empty(legacy.ParksWithoutDatedHours);
        Assert.Single(legacy.Parks);
    }
}
