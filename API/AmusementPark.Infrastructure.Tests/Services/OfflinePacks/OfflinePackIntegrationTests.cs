using System.Diagnostics;
using System.Security.Cryptography;
using System.Text.Json;
using AmusementPark.Application.Features.BackgroundJobs.Models;
using AmusementPark.Application.Features.OfflinePacks.Ports;
using AmusementPark.Application.Features.OfflinePacks.Services;
using AmusementPark.Application.Features.Parks.Services;
using AmusementPark.Core.Domain.Parks;
using AmusementPark.Core.Domain.Images;
using AmusementPark.Infrastructure.Configuration.Images;
using AmusementPark.Infrastructure.Persistence.Mongo.Documents.Images;
using AmusementPark.Infrastructure.Configuration.Mongo;
using AmusementPark.Infrastructure.Persistence.Mongo.Documents.Parks;
using AmusementPark.Infrastructure.Persistence.Mongo.Documents.Common;
using Apf.Mobile.PackContracts;
using Moq;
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
        Assert.Single(accepted, x => x);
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

    [OfflinePackIntegrationFact]
    public Task FullSignedPackFromMongoThroughMinioAndGuardedCleanup() =>
        VerifySignedPackAsync(100);

    [OfflinePackIntegrationFact]
    public Task LargeSyntheticPackFromMongoThroughMinioAndGuardedCleanup() =>
        VerifySignedPackAsync(900);

    private async Task VerifySignedPackAsync(int itemCount)
    {
        using var timeout = new CancellationTokenSource(TimeSpan.FromSeconds(90));
        var ct = timeout.Token;
        var db = CreateFixtureDatabase();
        var approvalsDb = db.Client.GetDatabase(db.DatabaseNamespace.DatabaseName + "_approvals");
        var settings = new MongoDbSettings();
        var parks = db.GetCollection<ParkDocument>(settings.ParksCollectionName);
        var zones = db.GetCollection<ParkZoneDocument>(settings.ParkZonesCollectionName);
        var items = db.GetCollection<ParkItemDocument>(settings.ParkItemsCollectionName);
        const string parkId = "fixture-park";
        await parks.InsertOneAsync(new ParkDocument
        {
            Id = parkId, Name = "Synthetic park", IsVisible = true, Status = ParkStatus.Operating,
            Latitude = 50.1, Longitude = 3.1, Descriptions = new() { new() { LanguageCode = "fr", Value = "NOT_IN_PACK" } }
        }, cancellationToken: ct);
        await zones.InsertManyAsync(new[]
        {
            new ParkZoneDocument { Id = "public-zone", ParkId = parkId, IsVisible = true,
                Names = new() { new() { LanguageCode = "fr", Value = "Zone visible" } } },
            new ParkZoneDocument { Id = "hidden-zone", ParkId = parkId, IsVisible = false,
                Names = new() { new() { LanguageCode = "fr", Value = "NOT_IN_PACK" } } }
        }, cancellationToken: ct);
        ParkItemDocument Ride(string id, bool visible, string status) => new()
        {
            Id = id, ParkId = parkId, ZoneId = "hidden-zone", Name = id, IsVisible = visible,
            Category = ParkItemCategory.Attraction, Type = ParkItemType.RollerCoaster,
            AttractionDetails = new() { Status = status, ExternalId = "NOT_IN_PACK" },
            AttractionLocations = new() { Entrance = new GeoPointDocument { Latitude = 50.12, Longitude = 3.12 } }
        };
        var rides = Enumerable.Range(1, itemCount).Select(n => Ride($"ride-{n:D3}", true, "Operating"))
            .Concat(new[] { Ride("hidden-ride", false, "Operating"), Ride("closed-ride", true, "ClosedDefinitively") });
        await items.InsertManyAsync(rides, cancellationToken: ct);
        var catalog = new OfflinePackCatalogReader(db, settings);
        var projection = Assert.IsType<OfflinePackCatalogProjection>(await catalog.ReadAsync(parkId, "fr", ct));
        Assert.Single(projection.Zones);
        Assert.Equal(itemCount, projection.Items.Count);
        Assert.All(projection.Items, x => Assert.Null(x.ZoneId));
        Assert.DoesNotContain(projection.Points, x => x.EntityId == "hidden-ride" || x.EntityId == "closed-ride");
        Assert.Contains(projection.Points, x => x.EntityId == "ride-001" && x.Kind == "entrance" && x.LatitudeE6 == 50_120_000);
        Assert.Null(await catalog.ReadAsync(parkId, "en", ct));

        using Stream templateStream = typeof(OfflinePackIntegrationTests).Assembly
            .GetManifestResourceStream("Apf.OfflinePacks.SyntheticManifest")!;
        var template = JsonSerializer.Deserialize<PackManifestV1>(templateStream)!;
        var request = new OfflinePackBuildRequest(parkId, template.RevisionId, template.RevisionSequence, "fr", "essential");
        var now = new DateTimeOffset(2026, 12, 8, 0, 0, 0, TimeSpan.Zero);
        var approvalCollection = approvalsDb.GetCollection<BsonDocument>("offlinePackApprovals");
        await approvalCollection.InsertOneAsync(new BsonDocument
        {
            { "_id", "v1:fixture-park:fr:essential" }, { "approved", true },
            { "revisionId", request.RevisionId }, { "revisionSequence", request.RevisionSequence },
            { "projectionSha256", OfflinePackProjectionCodec.Fingerprint(projection) },
            { "rightId", template.Rights[0].Id }, { "manifestTemplateJson", JsonSerializer.Serialize(template) },
            { "revokedRevisionIds", new BsonArray() }
        }, cancellationToken: ct);
        var approvalReader = new OfflinePackProjectionApprovalReader(approvalsDb, db,
            new OfflinePackFixtureClock(now), "0.2.0", clockTrusted: true);
        var source = new QualifiedOfflinePackSource(catalog, approvalReader);
        var admission = new OfflinePackAdmissionLedger(db);
        Assert.True(await admission.TryReserveAsync(request, ct));
        var budget = new OfflinePackStorageBudget(db);
        var publications = new OfflinePackPublicationRepository(db);
        var mutex = new OfflinePackGenerationLock(db);
        var minio = new MinioClient().WithEndpoint("127.0.0.1", FixturePort("APF_OFFLINE_FIXTURE_MINIO_PORT"))
            .WithCredentials("apf-fixture", Environment.GetEnvironmentVariable("APF_OFFLINE_FIXTURE_MINIO_PASSWORD")!)
            .WithSSL(false).Build();
        string bucket = $"apf-offline-e2e-{itemCount}";
        await minio.MakeBucketAsync(new MakeBucketArgs().WithBucket(bucket), ct);
        var store = new MinioOfflinePackObjectStore(minio, bucket, "fixture-images", budget);
        string directory = Directory.CreateTempSubdirectory("apf-offline-e2e-").FullName;
        try
        {
            using var key = ECDsa.Create(ECCurve.NamedCurves.nistP256);
            string keyPath = Path.Combine(directory, "fixture.der");
            string trustPath = Path.Combine(directory, "trust.json");
            byte[] secret = key.ExportPkcs8PrivateKey();
            try { await File.WriteAllBytesAsync(keyPath, secret, ct); }
            finally { CryptographicOperations.ZeroMemory(secret); }
            await File.WriteAllTextAsync(trustPath, JsonSerializer.Serialize(new
            {
                ValidUntilUtc = now.AddDays(1),
                Keys = new[] { new { Id = "fixture-key", SpkiBase64Url = PackContractReader.EncodeBase64Url(key.ExportSubjectPublicKeyInfo()),
                    NotBeforeUtc = now.AddDays(-1), NotAfterUtc = now.AddDays(1) } },
                Revoked = Array.Empty<string>()
            }), ct);
            var trust = new PinnedOfflinePackTrustProvider(trustPath);
            var handler = new OfflinePackGenerationJobHandler(new(true), source, new OfflinePackBuilder(),
                new FileOfflinePackSigner("fixture-key", keyPath), trust, store, publications, admission, mutex);
            using var process = Process.GetCurrentProcess();
            var cpuBefore = process.TotalProcessorTime;
            var elapsed = Stopwatch.StartNew();
            var context = new DurableBackgroundJobExecutionContext("fixture-job", 1, JsonSerializer.SerializeToElement(request), null, 1, null);
            var result = await handler.HandleAsync(context, ct);
            elapsed.Stop();
            process.Refresh();
            output.WriteLine($"APF_OFFLINE_E2E synthetic_items={itemCount} elapsed_ms={elapsed.ElapsedMilliseconds} test_process_cpu_ms={(process.TotalProcessorTime - cpuBefore).TotalMilliseconds:F0} test_process_peak_working_set_bytes={process.PeakWorkingSet64} (not isolated pack RAM or VPS measurements)");
            Assert.Equal(DurableBackgroundJobHandlerOutcome.Succeeded, result.Outcome);
            Assert.True(await publications.IsCommittedAsync(request, ct));
            var pointer = OfflinePackPublicationRepository.Decode(await db.GetCollection<BsonDocument>("offlinePackPublications")
                .Find(Builders<BsonDocument>.Filter.Empty).SingleAsync(ct));
            Assert.Equal(3, pointer.Current.AdditionalChunks.Count);
            var envelope = await ReadObject(pointer.Current.Envelope.Key);
            using Stream schemaStream = typeof(OfflinePackBuilder).Assembly.GetManifestResourceStream("Apf.OfflinePacks.manifest-v1.schema.json")!;
            using var schema = JsonDocument.Parse(schemaStream);
            var validation = new PackValidationContext(parkId, "fr", "essential", "android", "0.2.0", now, true,
                new HashSet<string> { "catalog" }, 0, new HashSet<string>());
            var snapshot = await trust.GetAsync(ct);
            var manifest = PackContractReader.Read(envelope, snapshot, schema.RootElement, validation);
            Assert.Equal(4, manifest.Chunks.Count);
            foreach (var chunk in manifest.Chunks)
            {
                var reference = chunk.Role == "catalog" ? pointer.Current.Catalog :
                    pointer.Current.AdditionalChunks.Single(x => x.Path == chunk.Path).Object;
                byte[] compressed = await ReadObject(reference.Key);
                using var buffer = new MemoryStream(compressed);
                PackChunkIntegrity.VerifyTransfer(buffer, chunk);
                buffer.Position = 0;
                PackChunkIntegrity.VerifyGzipExpansion(buffer, chunk);
                buffer.Position = 0;
                using var gzip = new System.IO.Compression.GZipStream(buffer, System.IO.Compression.CompressionMode.Decompress);
                using var reader = new StreamReader(gzip);
                string json = await reader.ReadToEndAsync(ct);
                Assert.DoesNotContain("NOT_IN_PACK", json);
                Assert.DoesNotContain("hidden-zone", json);
                Assert.DoesNotContain("hidden-ride", json);
                Assert.DoesNotContain("closed-ride", json);
            }
            output.WriteLine($"APF_OFFLINE_E2E synthetic_items={itemCount} transfer_bytes={manifest.TotalTransferBytes} expanded_bytes={manifest.TotalExpandedBytes} envelope_bytes={envelope.Length}");
            Assert.Equal(DurableBackgroundJobHandlerOutcome.Succeeded, (await handler.HandleAsync(context, ct)).Outcome);

            // The test owns this private unversioned bucket and has no serving route or readers.
            // A real maintenance-fence provider is deliberately not registered in production.
            var orphan = await store.PutVerifiedAsync("synthetic orphan"u8.ToArray(), "application/json", ct);
            var fence = new Mock<IOfflinePackMaintenanceFence>(MockBehavior.Strict);
            var fenceHandle = new Mock<IAsyncDisposable>();
            fenceHandle.Setup(x => x.DisposeAsync()).Returns(ValueTask.CompletedTask);
            fence.Setup(x => x.TryEnterAsync(It.IsAny<CancellationToken>())).ReturnsAsync(fenceHandle.Object);
            var cleanup = new OfflinePackCleanupService(fence.Object, mutex, new OfflinePackCleanupInventory(db),
                new MinioOfflinePackCleanupObjectStore(minio, bucket, "fixture-images"));
            Assert.Equal(1, await cleanup.RunBatchAsync(ct));
            await Assert.ThrowsAsync<Minio.Exceptions.ObjectNotFoundException>(() =>
                minio.StatObjectAsync(new StatObjectArgs().WithBucket(bucket).WithObject(orphan.Key), ct));
            var retainedEnvelope = await ReadObject(pointer.Current.Envelope.Key);
            Assert.Equal(envelope, retainedEnvelope);
            Assert.Equal(5, (await new OfflinePackCleanupInventory(db).ReadReservationsAsync(ct)).Count);
            Assert.Equal(0, await cleanup.RunBatchAsync(ct));
            output.WriteLine($"APF_OFFLINE_E2E synthetic_items={itemCount} verified signed four-chunk pack, hidden records excluded, exact retry, orphan cleanup and retained manifest");
        }
        finally { Directory.Delete(directory, recursive: true); }

        async Task<byte[]> ReadObject(string objectKey)
        {
            using var memory = new MemoryStream();
            await minio.GetObjectAsync(new GetObjectArgs().WithBucket(bucket).WithObject(objectKey)
                .WithCallbackStream((stream, token) => stream.CopyToAsync(memory, token)), ct);
            return memory.ToArray();
        }
    }

    [OfflinePackIntegrationFact]
    public async Task PublicMediaReaderIncludesOnlyPublishedLocalParkMedia()
    {
        using var timeout = new CancellationTokenSource(TimeSpan.FromSeconds(90));
        var ct = timeout.Token;
        var db = CreateFixtureDatabase();
        var settings = new MongoDbSettings();
        var parks = db.GetCollection<ParkDocument>(settings.ParksCollectionName);
        string publicPlanKey = ParkOfficialMapStorageKeys.Build("fixture-park", "plan-public", "v1", "pdf");
        string hiddenPlanKey = ParkOfficialMapStorageKeys.Build("fixture-park", "plan-hidden", "v1", "pdf");
        string foreignPlanKey = ParkOfficialMapStorageKeys.Build("another-park", "plan-foreign", "v1", "pdf");
        string noAltPlanKey = ParkOfficialMapStorageKeys.Build("fixture-park", "plan-no-alt", "v1", "png");
        await parks.InsertOneAsync(new ParkDocument
        {
            Id = "fixture-park", Name = "Synthetic park", IsVisible = true, Status = ParkStatus.Operating,
            OfficialMaps = new()
            {
                new() { Id = "plan-public", Year = 2026, Format = ParkOfficialMapFormat.Pdf, IsVisible = true, LanguageCode = "fr", ContentType = "application/pdf", StorageKey = publicPlanKey },
                new() { Id = "plan-hidden", Year = 2027, Format = ParkOfficialMapFormat.Pdf, IsVisible = false, LanguageCode = "fr", ContentType = "application/pdf", StorageKey = hiddenPlanKey },
                new() { Id = "plan-foreign", Year = 2028, Format = ParkOfficialMapFormat.Pdf, IsVisible = true, LanguageCode = "fr", ContentType = "application/pdf", StorageKey = foreignPlanKey },
                new() { Id = "plan-no-alt", Year = 2029, Format = ParkOfficialMapFormat.Image, IsVisible = true, LanguageCode = "fr", ContentType = "image/png", StorageKey = noAltPlanKey }
            }
        }, cancellationToken: ct);
        var images = db.GetCollection<ImageDocument>(settings.ImagesCollectionName);
        ImageDocument Photo(string id, ImageOwnerType owner, string ownerId, bool published) => new()
        {
            Id = id, Path = "fixture/" + id, OwnerType = owner, OwnerId = ownerId, IsPublished = published,
            Category = owner == ImageOwnerType.ParkItem ? ImageCategory.ParkItem : ImageCategory.Park,
            Credits = new() { new() { LanguageCode = "fr", Value = "Synthetic credit " + id } }
        };
        await images.InsertManyAsync(new[]
        {
            Photo("public-park-photo", ImageOwnerType.Park, "fixture-park", true),
            Photo("public-item-photo", ImageOwnerType.ParkItem, "ride-visible", true),
            Photo("hidden-item-photo", ImageOwnerType.ParkItem, "ride-hidden", true),
            Photo("draft-photo", ImageOwnerType.Park, "fixture-park", false),
            Photo("user-photo", ImageOwnerType.User, "fixture-park", true)
        }, cancellationToken: ct);
        var minio = new MinioClient().WithEndpoint("127.0.0.1", FixturePort("APF_OFFLINE_FIXTURE_MINIO_PORT"))
            .WithCredentials("apf-fixture", Environment.GetEnvironmentVariable("APF_OFFLINE_FIXTURE_MINIO_PASSWORD")!)
            .WithSSL(false).Build();
        const string bucket = "apf-offline-media-source";
        await minio.MakeBucketAsync(new MakeBucketArgs().WithBucket(bucket), ct);
        byte[] png = Convert.FromBase64String("iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAQAAAC1HAwCAAAAC0lEQVR42mP8/x8AAwMCAO+jRZkAAAAASUVORK5CYII=");
        foreach (var id in new[] { "public-park-photo", "public-item-photo", "hidden-item-photo", "draft-photo", "user-photo" })
            await Put("fixture/" + id + ".png", "image/png", png);
        await Put(publicPlanKey, "application/pdf", "%PDF-1.4\n%%EOF"u8.ToArray());
        await Put(hiddenPlanKey, "application/pdf", "%PDF-1.4\n%%EOF"u8.ToArray());
        await Put(foreignPlanKey, "application/pdf", "%PDF-1.4\n%%EOF"u8.ToArray());
        await Put(noAltPlanKey, "image/png", png);
        var projection = new OfflinePackCatalogProjection(
            new Park { Id = "fixture-park", Name = "Synthetic park", IsVisible = true, Status = ParkStatus.Operating },
            Array.Empty<OfflinePackZoneRecord>(),
            new[] { new OfflinePackItemRecord("ride-visible", "Ride", null, "Attraction", "RollerCoaster") },
            Array.Empty<OfflinePackPointRecord>());
        var reader = new MinioOfflinePackMediaReader(db, settings, minio, new MinioImageStorageSettings { Bucket = bucket });
        var media = await reader.ReadAsync(projection, "fr", ct);
        Assert.Equal(new[] { "images/items/ride-visible/public-item-photo.png", "images/park/public-park-photo.png", "plans/plan-public.pdf" },
            media.Select(x => x.Path).OrderBy(x => x, StringComparer.Ordinal));
        var photo = Assert.Single(media, x => x.PublicId == "public-item-photo");
        Assert.Equal("Synthetic credit public-item-photo", photo.Attribution);
        Assert.Equal(png, photo.Bytes);
        Assert.DoesNotContain(await reader.ReadAsync(projection, "en", ct), x => x.Role == "plan");
        await images.UpdateOneAsync(x => x.Id == "public-item-photo", Builders<ImageDocument>.Update.Set(x => x.IsPublished, false), cancellationToken: ct);
        Assert.NotEqual(OfflinePackProjectionCodec.Fingerprint(projection, media),
            OfflinePackProjectionCodec.Fingerprint(projection, await reader.ReadAsync(projection, "fr", ct)));
        output.WriteLine("APF_OFFLINE_MEDIA public catalogue media only, credits and withdrawal fingerprint passed");

        async Task Put(string path, string mime, byte[] bytes)
        {
            using var stream = new MemoryStream(bytes, writable: false);
            await minio.PutObjectAsync(new PutObjectArgs().WithBucket(bucket).WithObject(path)
                .WithStreamData(stream).WithObjectSize(bytes.Length).WithContentType(mime), ct);
        }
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
