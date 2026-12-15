using AmusementPark.Infrastructure.Persistence.Mongo.Repositories;
using MongoDB.Bson;
using Xunit;

namespace AmusementPark.Infrastructure.Tests.Persistence.Mongo.Repositories;

public sealed class MongoOfflinePackSourceWriteFenceTests
{
    [Fact]
    public void OnlyExactScalarConsistentStateIsAccepted()
    {
        foreach (bool open in new[] { true, false })
        {
            BsonDocument valid = State(2L, open, open);
            Assert.True(MongoOfflinePackSourceWriteFence.TryReadState(valid, out long epoch, out bool admission));
            Assert.Equal(2L, epoch);
            Assert.Equal(open, admission);
            Assert.False(MongoOfflinePackSourceWriteFence.TryReadState(State(2L, open, !open), out _, out _));
            Assert.False(MongoOfflinePackSourceWriteFence.TryReadState(State(2L, new BsonArray { open }, open), out _, out _));
            Assert.False(MongoOfflinePackSourceWriteFence.TryReadState(State(2L, open, new BsonArray { open }), out _, out _));
        }
        foreach (BsonValue malformed in new BsonValue[] { BsonNull.Value, new BsonDouble(2), new BsonString("2"),
            new BsonArray { 2L }, new BsonInt64(0), new BsonInt64(-1), new BsonInt64(long.MaxValue) })
        {
            Assert.False(MongoOfflinePackSourceWriteFence.TryReadState(State(malformed, false, false), out _, out _));
        }
        Assert.False(MongoOfflinePackSourceWriteFence.TryReadState(null, out _, out _));
        BsonDocument wrong = State(2L, false, false);
        wrong["_id"] = "other";
        Assert.False(MongoOfflinePackSourceWriteFence.TryReadState(wrong, out _, out _));
        Assert.True(MongoOfflinePackSourceWriteFence.TryReadState(State(2, false, false), out _, out _));
    }

    private static BsonDocument State(BsonValue epoch, BsonValue open, BsonValue frozen) => new()
    {
        { "_id", "pilot-v1" }, { "sourceEpoch", epoch },
        { "admissionOpen", open }, { "sourceSnapshotFrozen", frozen }
    };
}
