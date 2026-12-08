using System.Diagnostics;
using System.Security.Cryptography;
using AmusementPark.Application.Features.OfflinePacks.Models;
using AmusementPark.Infrastructure.Persistence.Mongo.Repositories;
using AmusementPark.Infrastructure.Services.OfflinePacks;
using Minio;
using Minio.DataModel.Args;
using MongoDB.Bson;
using MongoDB.Driver;
using Xunit;
using Xunit.Abstractions;

namespace AmusementPark.Infrastructure.Tests.Services.OfflinePacks;

public sealed class OfflinePackIntegrationTests(ITestOutputHelper output)
{
    [OfflinePackIntegrationFact]
    public async Task MongoSerializesWritersAndReservationsAndRetainsPreviousRevision()
    {
        using var timeout = new CancellationTokenSource(TimeSpan.FromSeconds(90));
        var ct = timeout.Token;
        var db = CreateFixtureDatabase();
        var mutex = new OfflinePackGenerationLock(db);
        var other = new OfflinePackGenerationLock(db);
        await using (var first = await mutex.TryAcquireAsync(ct))
        {
            Assert.NotNull(first);
            Assert.Null(await other.TryAcquireAsync(ct));
        }
        await using (var next = await other.TryAcquireAsync(ct)) Assert.NotNull(next);

        var ledger = new OfflinePackAdmissionLedger(db);
        var requests = Enumerable.Range(1, 36).Select(i => Request(i)).ToArray();
        var outcomes = new List<bool>();
        foreach (var batch in requests.Chunk(6))
            outcomes.AddRange(await Task.WhenAll(batch.Select(r => ledger.TryReserveAsync(r, ct))));
        Assert.Equal(OfflinePackAdmissionLedger.MaximumPilotReservations, outcomes.Count(x => x));
        Assert.True(await ledger.TryReserveAsync(requests[0], ct));
        Assert.False(await ledger.TryReserveAsync(Request(100), ct));

        var budget = new OfflinePackStorageBudget(db);
        // Seed an internally consistent near-cap ledger in this isolated test only.
        const int max = OfflinePackStorageLimits.MaximumObjects;
        const int size = OfflinePackStorageLimits.MaximumObjectBytes;
        var objects = new BsonDocument(Enumerable.Range(1, max - 1).Select(i =>
            new BsonElement(i.ToString("x64"), new BsonInt64(size))));
        await db.GetCollection<BsonDocument>("offlinePackStorageBudget").InsertOneAsync(new BsonDocument
        {
            { "_id", "storage-v1" }, { "objects", objects }, { "count", max - 1 },
            { "bytes", (long)(max - 1) * size }
        }, cancellationToken: ct);
        var candidates = new[] { new string('a',64), new string('b',64) };
        var accepted = await Task.WhenAll(candidates.Select(h => budget.TryReserveAsync(h, size, ct)));
        Assert.Single(accepted.Where(x => x));
        Assert.True(await budget.TryReserveAsync(candidates[Array.IndexOf(accepted,true)], size, ct));
        Assert.False(await budget.TryReserveAsync(new string('c',64), 1, ct));

        var publications = new OfflinePackPublicationRepository(db);
        var revision1 = Publication(1);
        Assert.True(await publications.TryCommitAsync(revision1, ct));
        Assert.True(await publications.TryCommitAsync(Publication(2), ct));
        Assert.False(await publications.TryCommitAsync(revision1, ct));
        var competing = await Task.WhenAll(publications.TryCommitAsync(Publication(3), ct),
            publications.TryCommitAsync(Publication(4), ct));
        Assert.Contains(true, competing);
        var pointer = await db.GetCollection<BsonDocument>("offlinePackPublications")
            .Find(Builders<BsonDocument>.Filter.Empty).SingleAsync(ct);
        Assert.InRange(pointer["current"]["sequence"].ToInt64(), 3L, 4L);
        Assert.True(pointer["previous"]["sequence"].ToInt64() < pointer["current"]["sequence"].ToInt64());
        output.WriteLine("APF_OFFLINE_MONGO lock, quota, replay, CAS and previous pointer passed");
    }

    [OfflinePackIntegrationFact]
    public async Task MinioStoresAndVerifiesExactBytesWithDeduplication()
    {
        using var timeout = new CancellationTokenSource(TimeSpan.FromSeconds(90));
        var ct = timeout.Token;
        var db = CreateFixtureDatabase();
        int port = FixturePort("APF_OFFLINE_FIXTURE_MINIO_PORT");
        var client = new MinioClient().WithEndpoint("127.0.0.1", port)
            .WithCredentials("apf-fixture", Environment.GetEnvironmentVariable("APF_OFFLINE_FIXTURE_MINIO_PASSWORD")
                ?? throw new InvalidOperationException("Missing fixture credential")).WithSSL(false).Build();
        const string bucket = "apf-offline-fixture";
        await client.MakeBucketAsync(new MakeBucketArgs().WithBucket(bucket), ct);
        var store = new MinioOfflinePackObjectStore(client, bucket, "fixture-images", new OfflinePackStorageBudget(db));
        byte[] bytes = "synthetic offline object"u8.ToArray();
        var stopwatch = Stopwatch.StartNew();
        var first = await store.PutVerifiedAsync(bytes, "application/json", ct);
        var second = await store.PutVerifiedAsync(bytes, "application/json", ct);
        Assert.Equal(first, second);
        Assert.Equal(Convert.ToHexString(SHA256.HashData(bytes)).ToLowerInvariant(), first.Sha256);
        Assert.Equal(bytes.LongLength, first.Length);
        // Inject corruption into the disposable fixture, never into production objects.
        byte[] invalid = bytes.ToArray();
        invalid[0] ^= 1;
        using var corrupted = new MemoryStream(invalid);
        await client.PutObjectAsync(new PutObjectArgs().WithBucket(bucket).WithObject(first.Key)
            .WithStreamData(corrupted).WithObjectSize(invalid.LongLength).WithContentType("application/json"), ct);
        await Assert.ThrowsAsync<FormatException>(() => store.PutVerifiedAsync(bytes, "application/json", ct));
        output.WriteLine($"APF_OFFLINE_MINIO exact bytes/dedup/corruption passed; synthetic elapsed_ms={stopwatch.ElapsedMilliseconds}");
    }

    private static IMongoDatabase CreateFixtureDatabase()
    {
        int port = FixturePort("APF_OFFLINE_FIXTURE_MONGO_PORT");
        var settings = MongoClientSettings.FromConnectionString($"mongodb://127.0.0.1:{port}/?directConnection=true");
        settings.ServerSelectionTimeout = TimeSpan.FromSeconds(10);
        return new MongoClient(settings).GetDatabase("apf_offline_fixture_" + Guid.NewGuid().ToString("N"));
    }

    private static int FixturePort(string variable)
    {
        if (Environment.GetEnvironmentVariable("APF_OFFLINE_FIXTURE_ENABLED") != "1"
            || !int.TryParse(Environment.GetEnvironmentVariable(variable), out int port) || port is < 1024 or > 65535)
            throw new InvalidOperationException("Missing isolated fixture port.");
        return port;
    }

    private static OfflinePackBuildRequest Request(int n) => new("fixture-park", $"r{n}", n, "fr", "essential");
    private static OfflinePackPublication Publication(int n) => new(Request(n), Object('a'), Object('b'), new string('c',64));
    private static OfflinePackObjectReference Object(char value)
    {
        string hash = new(value,64);
        return new($"v1/sha256/{hash[..2]}/{hash}", hash, 100);
    }
}
