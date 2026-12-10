using System.Net;
using System.Security.Cryptography;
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
        Mock<IOfflinePackReadService> service = new(MockBehavior.Strict);
        service.SetupGet(x => x.PilotParkIds).Returns(new[] { "fixture-park", "hidden-park" });
        service.Setup(x => x.OpenAsync(It.IsAny<OfflinePackReadRequest>(), It.IsAny<string?>(),
                It.IsAny<string?>(), It.IsAny<CancellationToken>()))
            .ReturnsAsync((OfflinePackReadRequest request, string? revision, string? chunk, CancellationToken _) =>
            {
                if (request.ParkId != "fixture-park" || !allowed)
                {
                    return OfflinePackReadSession.Denied(OfflinePackReadDecision.Hidden);
                }
                Interlocked.Increment(ref opened);
                Mock<IAsyncDisposable> fence = new(MockBehavior.Strict);
                fence.Setup(x => x.DisposeAsync()).Callback(() => Interlocked.Increment(ref completed))
                    .Returns(ValueTask.CompletedTask);
                OfflinePackObjectReference reference = new($"v1/sha256/{sha[..2]}/{sha}", sha, bytes.Length);
                OfflinePackPublication publication = new(new("fixture-park", "r1", 1, "fr", "essential"),
                    reference, reference, sha) { ProjectionSha256 = sha, ApprovalStamp = sha };
                // HTTP adapter fixture only: the signed real manifest is verified in Application
                // and Mongo/MinIO tests. This response never serializes a fabricated manifest.
                OfflinePackVerifiedArtifact artifact = new(publication, null!, bytes, DateTimeOffset.UtcNow.AddMinutes(1));
                return OfflinePackReadSession.Available(artifact, bytes, "application/gzip", sha,
                    DateTimeOffset.UtcNow.AddSeconds(10), fence.Object);
            });

        WebApplicationBuilder builder = WebApplication.CreateBuilder(new WebApplicationOptions
        {
            ApplicationName = typeof(OfflinePacksController).Assembly.GetName().Name!,
            EnvironmentName = "Testing"
        });
        builder.WebHost.UseKestrel().UseUrls("http://127.0.0.1:0");
        builder.Services.AddControllers().AddApplicationPart(typeof(OfflinePacksController).Assembly);
        builder.Services.AddSingleton(service.Object);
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
        Assert.Equal(8, opened);
        Assert.Equal(8, completed);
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
}
