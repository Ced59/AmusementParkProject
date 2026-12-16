using System.Net;
using System.Security.Cryptography;
using System.Text.Json;
using System.Collections.Concurrent;
using System.Threading.RateLimiting;
using AmusementPark.Application.Features.OfflinePacks.Models;
using AmusementPark.Application.Features.OfflinePacks.Ports;
using AmusementPark.Core.OfflinePacks.Readiness;
using AmusementPark.WebAPI.Controllers;
using AmusementPark.WebAPI.RateLimiting;
using Apf.Mobile.PackContracts;
using Microsoft.AspNetCore.Builder;
using Microsoft.AspNetCore.Hosting;
using Microsoft.AspNetCore.RateLimiting;
using Microsoft.Extensions.DependencyInjection;
using Moq;
using Xunit;

namespace AmusementPark.WebAPI.Tests.Controllers;

/// <summary>Actual loopback Kestrel HTTP fixture; no production network, database or credentials.
/// The Mongo/MinIO integration tests separately exercise the real serving gate and bytes.</summary>
public sealed class OfflinePacksHttpTests
{
    [Fact]
    public async Task PrivateReadsRequireSingleUseDeviceSignatureBeforeOpeningAnySession()
    {
        using CancellationTokenSource timeout = new(TimeSpan.FromSeconds(30));
        CancellationToken ct = timeout.Token;
        const string challenge = "X-APF-Pack-Challenge";
        const string proof = "X-APF-Pack-Proof";
        const string path = "/mobile/offline-packs/fixture-park/fr/essential/r1/chunks/catalog";
        const string query = "?platform=android&appVersion=0.2.4&capabilities=catalog";
        const string url = path + query;
        using ECDsa key = ECDsa.Create(ECCurve.NamedCurves.nistP256);
        using ECDsa other = ECDsa.Create(ECCurve.NamedCurves.nistP256);
        DateTimeOffset now = DateTimeOffset.UtcNow;
        long ticks = 0;
        Mock<TimeProvider> time = new();
        time.Setup(x => x.GetUtcNow()).Returns(() => now);
        time.SetupGet(x => x.TimestampFrequency).Returns(TimeSpan.TicksPerSecond);
        time.Setup(x => x.GetTimestamp()).Returns(() => ticks);
        Mock<IOfflinePackReadService> reads = new(MockBehavior.Strict);
        reads.Setup(x => x.OpenAsync(It.IsAny<OfflinePackReadRequest>(), "r1", "catalog", It.IsAny<CancellationToken>()))
            .ReturnsAsync(() => OfflinePackReadSession.Denied(OfflinePackReadDecision.Hidden));
        WebApplicationBuilder builder = WebApplication.CreateBuilder(new WebApplicationOptions
        {
            ApplicationName = typeof(OfflinePacksController).Assembly.GetName().Name!,
            EnvironmentName = "Production"
        });
        builder.WebHost.UseKestrel().UseUrls("http://127.0.0.1:0");
        builder.Services.AddControllers().AddApplicationPart(typeof(OfflinePacksController).Assembly);
        builder.Services.AddSingleton(reads.Object);
        builder.Services.AddSingleton(time.Object);
        builder.Services.AddSingleton(new OfflinePackDeviceGrant("fixture-park", "0.2.4",
            Convert.ToBase64String(key.ExportSubjectPublicKeyInfo()), now, now.AddMinutes(5)));
        builder.Services.AddSingleton<OfflinePackDeviceAccess>();
        await using WebApplication app = builder.Build();
        app.MapControllers();
        await app.StartAsync(ct);
        using HttpClient client = new() { BaseAddress = new Uri(app.Urls.Single()) };
        foreach (string target in new[] { url.Replace("fixture-park", "other"), url.Replace("android", "ios"),
            url.Replace("0.2.4", "0.2.3"), url + "&capabilities=catalog", url.Replace("/fr/", "/en/") })
        {
            using HttpResponseMessage denied = await client.GetAsync(target, ct);
            Assert.Equal(HttpStatusCode.NotFound, denied.StatusCode);
            Assert.False(denied.Headers.Contains(challenge));
        }
        foreach (string target in new[] { "/mobile/offline-packs/catalogue" + query + "&locale=fr&tier=essential&page=1",
            "/mobile/offline-packs/fixture-park/fr/essential/readiness" + query, path.Replace("chunks/catalog", "manifest") + query })
        {
            _ = await Issue(target);
        }

        string nonce = await Issue(url);
        await Submit(nonce, other);
        await Submit(nonce, key);
        await Submit(await Issue(url), key, "bytes=3-");
        nonce = await Issue(url);
        ticks = TimeSpan.FromSeconds(15).Ticks;
        await Submit(nonce, key);
        reads.VerifyNoOtherCalls();
        nonce = await Issue(url);
        await Task.WhenAll(Submit(nonce, key), Submit(nonce, key));
        reads.Verify(x => x.OpenAsync(It.IsAny<OfflinePackReadRequest>(), "r1", "catalog",
            It.IsAny<CancellationToken>()), Times.Once);
        now = now.AddMinutes(5);
        using HttpResponseMessage expired = await client.GetAsync(url, ct);
        Assert.Equal(HttpStatusCode.NotFound, expired.StatusCode);
        Assert.False(expired.Headers.Contains(challenge));
        reads.VerifyNoOtherCalls();

        async Task<string> Issue(string target)
        {
            using HttpResponseMessage response = await client.GetAsync(target, ct);
            Assert.Equal(HttpStatusCode.Unauthorized, response.StatusCode);
            Assert.True(response.Headers.CacheControl?.NoStore);
            string value = Assert.Single(response.Headers.GetValues(challenge));
            Assert.Matches("^[a-f0-9]{64}$", value);
            return value;
        }

        async Task Submit(string value, ECDsa signer, string range = "bytes=2-")
        {
            using HttpRequestMessage request = new(HttpMethod.Get, url);
            string message = $"apf-dev-pack-v1\n{value}\nGET\n{url}\nbytes=2-\n\n";
            request.Headers.Add(challenge, value);
            request.Headers.Add(proof, Convert.ToHexString(signer.SignData(System.Text.Encoding.UTF8.GetBytes(message),
                HashAlgorithmName.SHA256, DSASignatureFormat.Rfc3279DerSequence)));
            request.Headers.Add("Range", range);
            using HttpResponseMessage response = await client.SendAsync(request, ct);
            // The authorized request reaches the intentionally hidden fixture as well.
            Assert.Equal(HttpStatusCode.NotFound, response.StatusCode);
        }
    }

    [Fact]
    public async Task HttpVerbsRangesConditionalWithdrawalAndCompletionUseFreshSessions()
    {
        using CancellationTokenSource timeout = new(TimeSpan.FromSeconds(30));
        CancellationToken ct = timeout.Token;
        byte[] bytes = "0123456789"u8.ToArray();
        string sha = Convert.ToHexString(SHA256.HashData(bytes)).ToLowerInvariant();
        string etag = "\"" + sha + "\"";
        bool allowed = true;
        int opened = 0;
        int completed = 0;
        ConcurrentQueue<OfflinePackReadRequest> requests = new();
        Mock<IOfflinePackReadService> service = new(MockBehavior.Strict);
        service.SetupGet(x => x.PilotParkIds).Returns(new[] { "fixture-park", "hidden-park" });
        service.Setup(x => x.OpenAsync(It.IsAny<OfflinePackReadRequest>(), It.IsAny<string?>(),
                It.IsAny<string?>(), It.IsAny<CancellationToken>()))
            .ReturnsAsync((OfflinePackReadRequest request, string? revision, string? chunk, CancellationToken _) =>
            {
                if (!request.IsValid() || request.ParkId != "fixture-park" || !allowed
                    || revision is not null && revision != "r1" || chunk is not null && chunk != "catalog")
                {
                    return OfflinePackReadSession.Denied(OfflinePackReadDecision.Hidden);
                }
                requests.Enqueue(request);
                Interlocked.Increment(ref opened);
                Mock<IAsyncDisposable> fence = new(MockBehavior.Strict);
                fence.Setup(x => x.DisposeAsync()).Callback(() => Interlocked.Increment(ref completed))
                    .Returns(ValueTask.CompletedTask);
                OfflinePackObjectReference reference = new($"v1/sha256/{sha[..2]}/{sha}", sha, bytes.Length);
                OfflinePackPublication publication = new(new("fixture-park", "r1", 1, "fr", "essential"),
                    reference, reference, sha) { ProjectionSha256 = sha, ApprovalStamp = sha };
                // HTTP contract fixture only; cryptographic eligibility is independently
                // exercised with the real reader in Application and Mongo/MinIO tests.
                OfflinePackVerifiedArtifact artifact = new(publication, FixtureManifest(sha, bytes.Length),
                    bytes, DateTimeOffset.UtcNow.AddMinutes(1));
                return OfflinePackReadSession.Available(artifact, bytes, "application/gzip", sha,
                    DateTimeOffset.UtcNow.AddSeconds(10), fence.Object);
            });

        WebApplicationBuilder builder = WebApplication.CreateBuilder(new WebApplicationOptions
        {
            ApplicationName = typeof(OfflinePacksController).Assembly.GetName().Name!,
            EnvironmentName = "Staging"
        });
        builder.WebHost.UseKestrel().UseUrls("http://127.0.0.1:0");
        builder.Services.AddControllers().AddApplicationPart(typeof(OfflinePacksController).Assembly);
        builder.Services.AddSingleton(service.Object);
        builder.Services.AddSingleton<OfflinePackDeviceAccess>();
        builder.Services.AddOutputCache();
        builder.Services.AddRateLimiter(options =>
            options.AddFixedWindowLimiter(RateLimitPolicyNames.OfflinePackReads, limiter =>
            {
                limiter.PermitLimit = 50;
                limiter.Window = TimeSpan.FromMinutes(1);
                limiter.QueueLimit = 0;
                limiter.AutoReplenishment = true;
            }));
        await using WebApplication app = builder.Build();
        app.UseRouting();
        app.UseRateLimiter();
        app.UseOutputCache();
        app.MapControllers();
        await app.StartAsync(ct);
        using HttpClient client = new() { BaseAddress = new Uri(app.Urls.Single()), Timeout = TimeSpan.FromSeconds(15) };
        const string url = "mobile/offline-packs/fixture-park/fr/essential/r1/chunks/catalog?platform=android&appVersion=0.2.0";
        await Check(HttpMethod.Get, HttpStatusCode.OK, bytes);
        await Check(HttpMethod.Head, HttpStatusCode.OK, Array.Empty<byte>(), range: "bytes=2-4");
        await Check(HttpMethod.Get, HttpStatusCode.PartialContent, "234"u8.ToArray(), range: "bytes=2-4");
        await Check(HttpMethod.Get, HttpStatusCode.PartialContent, "789"u8.ToArray(), range: "bytes=-3", ifRange: etag);
        await Check(HttpMethod.Get, HttpStatusCode.OK, bytes, range: "bytes=2-4", ifRange: "\"old\"");
        await Check(HttpMethod.Get, HttpStatusCode.RequestedRangeNotSatisfiable, Array.Empty<byte>(), range: "bytes=99-");
        await Check(HttpMethod.Get, HttpStatusCode.NotModified, Array.Empty<byte>(), ifNoneMatch: "W/" + etag);
        await Check(HttpMethod.Head, HttpStatusCode.NotModified, Array.Empty<byte>(), ifNoneMatch: etag);
        // Follow the URLs as advertised, without reconstructing compatibility parameters.
        // Both discovery surfaces must preserve the non-default client capability set.
        foreach (string discovery in new[]
        {
            "mobile/offline-packs/fixture-park/fr/essential/readiness?platform=ios&appVersion=0.2.3&capabilities=plan,catalog",
            "mobile/offline-packs/catalogue?locale=fr&tier=essential&platform=ios&appVersion=0.2.3&capabilities=plan,catalog&page=1"
        })
        {
            using HttpResponseMessage summaryResponse = await client.GetAsync(discovery, ct);
            Assert.Equal(HttpStatusCode.OK, summaryResponse.StatusCode);
            using JsonDocument document = JsonDocument.Parse(await summaryResponse.Content.ReadAsByteArrayAsync(ct));
            JsonElement summary = discovery.Contains("/catalogue?", StringComparison.Ordinal)
                ? document.RootElement.GetProperty("items")[0] : document.RootElement;
            Assert.Equal("available", summary.GetProperty("status").GetString());
            string manifestUrl = summary.GetProperty("manifestUrl").GetString()!;
            string chunkUrl = summary.GetProperty("chunksUrlPrefix").GetString()!
                + Uri.EscapeDataString("catalog") + summary.GetProperty("chunksUrlQuery").GetString();
            foreach (string advertised in new[] { manifestUrl, chunkUrl })
            {
                Assert.False(Uri.TryCreate(advertised, UriKind.Absolute, out _));
                using HttpResponseMessage download = await client.GetAsync(advertised, ct);
                Assert.Equal(HttpStatusCode.OK, download.StatusCode);
                Assert.Equal(bytes, await download.Content.ReadAsByteArrayAsync(ct));
            }
        }
        Assert.Equal(6, requests.Count(x => x.Platform == "ios" && x.AppVersion == "0.2.3"
            && x.Capabilities.SetEquals(new[] { "catalog", "plan" })));
        allowed = false;
        await Check(HttpMethod.Get, HttpStatusCode.NotFound, Array.Empty<byte>(), ifNoneMatch: etag, permitted: false);
        await Check(HttpMethod.Head, HttpStatusCode.NotFound, Array.Empty<byte>(), permitted: false);
        using HttpResponseMessage hidden = await client.GetAsync(
            "mobile/offline-packs/hidden-park/fr/essential/readiness?platform=android&appVersion=0.2.0", ct);
        Assert.Equal(HttpStatusCode.NotFound, hidden.StatusCode);
        Assert.Null(hidden.Headers.ETag);
        using HttpResponseMessage catalogue = await client.GetAsync(
            "mobile/offline-packs/catalogue?locale=fr&tier=essential&platform=android&appVersion=0.2.0&page=2", ct);
        Assert.Equal(HttpStatusCode.OK, catalogue.StatusCode);
        string body = await catalogue.Content.ReadAsStringAsync(ct);
        Assert.DoesNotContain("hidden-park", body);
        Assert.DoesNotContain("manifestUrl", body);

        // OnCompleted may execute just after HttpClient consumes the final body.
        while (Volatile.Read(ref completed) != Volatile.Read(ref opened))
        {
            await Task.Delay(20, ct);
        }
        Assert.Equal(14, opened);
        Assert.Equal(14, completed);
        await app.StopAsync(ct);

        async Task Check(HttpMethod method, HttpStatusCode status, byte[] expected,
            string? range = null, string? ifRange = null, string? ifNoneMatch = null, bool permitted = true)
        {
            using HttpRequestMessage request = new(method, url);
            if (range is not null)
            {
                request.Headers.TryAddWithoutValidation("Range", range);
            }
            if (ifRange is not null)
            {
                request.Headers.TryAddWithoutValidation("If-Range", ifRange);
            }
            if (ifNoneMatch is not null)
            {
                request.Headers.TryAddWithoutValidation("If-None-Match", ifNoneMatch);
            }
            using HttpResponseMessage response = await client.SendAsync(request, ct);
            Assert.Equal(status, response.StatusCode);
            Assert.Equal(expected, await response.Content.ReadAsByteArrayAsync(ct));
            Assert.True(response.Headers.CacheControl?.NoStore == true);
            Assert.Equal(permitted ? etag : null, response.Headers.ETag?.ToString());
            if (status == HttpStatusCode.PartialContent)
            {
                Assert.NotNull(response.Content.Headers.ContentRange);
                Assert.Equal(expected.Length, response.Content.Headers.ContentLength);
            }
            if (status == HttpStatusCode.RequestedRangeNotSatisfiable)
            {
                Assert.Equal("bytes */10", response.Content.Headers.ContentRange?.ToString());
            }
        }
    }

    private static PackManifestV1 FixtureManifest(string sha, int bytes) => new()
    {
        ContractMajor = 1, SchemaVersion = 1, PackId = "fixture-pack", ParkId = "fixture-park",
        RevisionId = "r1", RevisionSequence = 1, Locale = "fr", Tier = "essential",
        CreatedAtUtc = "2026-12-08T00:00:00Z", PublishedAtUtc = "2026-12-08T00:00:00Z",
        ExpiresAtUtc = "2026-12-31T00:00:00Z", FallbackLocales = Array.Empty<string>(),
        Compatibility = new()
        {
            Android = new() { MinApp = "0.2.0", MaxApp = "0.2.9" },
            Ios = new() { MinApp = "0.2.0", MaxApp = "0.2.9" },
            RequiredCapabilities = new[] { "catalog" }
        },
        Readiness = new()
        {
            Catalog = true, Map = false, Plan = false, Hours = false,
            Pricing = false, Restrictions = false, Live = false, Routing = false
        },
        Sources = Array.Empty<PackManifestV1SourcesItem>(), Rights = Array.Empty<PackManifestV1RightsItem>(),
        ValidityByDataType = new()
        {
            Catalog = "2026-12-31T00:00:00Z", Map = null, Plan = null,
            Hours = null, Pricing = null, Restrictions = null
        },
        Chunks = new PackManifestV1ChunksItem[]
        {
            new()
            {
                Id = "catalog", Role = "catalog", Format = "json-gzip", Path = "catalog.json.gz",
                TransferBytes = bytes, ExpandedBytes = bytes, Sha256 = sha, ContentType = "application/gzip",
                RightId = "fixture-right", Etag = "\"" + sha + "\""
            }
        },
        TotalTransferBytes = bytes, TotalExpandedBytes = bytes, RequiredFreeBytes = bytes * 2
    };

}
