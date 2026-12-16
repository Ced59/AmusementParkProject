using AmusementPark.Application.Features.OfflinePacks.Models;
using AmusementPark.Application.Features.OfflinePacks.Ports;
using AmusementPark.Core.OfflinePacks.Readiness;
using AmusementPark.WebAPI.RateLimiting;
using AmusementPark.WebAPI.Responses;
using Apf.Mobile.PackContracts;
using Microsoft.AspNetCore.Authorization;
using Microsoft.AspNetCore.Http;
using Microsoft.AspNetCore.Mvc;
using Microsoft.AspNetCore.OutputCaching;
using Microsoft.AspNetCore.RateLimiting;
using Microsoft.Net.Http.Headers;

namespace AmusementPark.WebAPI.Controllers;

/// <summary>Bounded pilot read-only API. No arbitrary storage key, direct MinIO URL or
/// generation route. A session owns its distributed exclusive fence until the body ends.
/// Private device authorization runs before any production read.</summary>
[ApiController]
[Route("mobile/offline-packs")]
[AllowAnonymous]
[ServiceFilter<OfflinePackDeviceAccess>]
[ResponseCache(NoStore = true, Location = ResponseCacheLocation.None)]
[OutputCache(NoStore = true)]
[EnableRateLimiting(RateLimitPolicyNames.OfflinePackReads)]
public sealed class OfflinePacksController(IOfflinePackReadService reads) : ControllerBase
{
    [HttpGet("catalogue")]
    public async Task CatalogueAsync([FromQuery] string locale = "", [FromQuery] string tier = "",
        [FromQuery] string platform = "", [FromQuery] string appVersion = "",
        [FromQuery] string capabilities = "catalog", [FromQuery] int page = 1,
        CancellationToken cancellationToken = default)
    {
        PrepareHeaders();
        IReadOnlyList<string> parks = reads.PilotParkIds;
        if (page < 1 || page > 4 || parks.Count > 4)
        {
            Response.StatusCode = StatusCodes.Status400BadRequest;
            return;
        }
        if (page > parks.Count)
        {
            await Response.WriteAsJsonAsync(new { items = Array.Empty<object>(), nextPage = (int?)null },
                cancellationToken: cancellationToken);
            return;
        }
        string park = parks[page - 1];
        OfflinePackReadRequest request = RequestFor(park, locale, tier, platform, appVersion, capabilities);
        await WithSessionAsync(request, null, null, cancellationToken, async (session, token) =>
        {
            object[] items = session.Decision == OfflinePackReadDecision.Hidden
                ? Array.Empty<object>() : new[] { Summary(request, session) };
            await Response.WriteAsJsonAsync(new { items, nextPage = page < parks.Count ? (int?)(page + 1) : null },
                cancellationToken: token);
        });
    }

    [HttpGet("{parkId}/{locale}/{tier}/readiness")]
    public async Task ReadinessAsync([FromRoute] string parkId, [FromRoute] string locale, [FromRoute] string tier,
        [FromQuery] string platform = "", [FromQuery] string appVersion = "", [FromQuery] string capabilities = "catalog",
        CancellationToken cancellationToken = default)
    {
        PrepareHeaders();
        OfflinePackReadRequest request = RequestFor(parkId, locale, tier, platform, appVersion, capabilities);
        await WithSessionAsync(request, null, null, cancellationToken, async (session, token) =>
        {
            if (session.Decision == OfflinePackReadDecision.Hidden)
            {
                Response.StatusCode = StatusCodes.Status404NotFound;
                return;
            }
            await Response.WriteAsJsonAsync(Summary(request, session), cancellationToken: token);
        });
    }

    [HttpGet("{parkId}/{locale}/{tier}/{revisionId}/manifest")]
    [HttpHead("{parkId}/{locale}/{tier}/{revisionId}/manifest")]
    public Task ManifestAsync([FromRoute] string parkId, [FromRoute] string locale, [FromRoute] string tier,
        [FromRoute] string revisionId, [FromQuery] string platform = "", [FromQuery] string appVersion = "",
        [FromQuery] string capabilities = "catalog", CancellationToken cancellationToken = default) =>
        TransferAsync(RequestFor(parkId, locale, tier, platform, appVersion, capabilities), revisionId, null, cancellationToken);

    [HttpGet("{parkId}/{locale}/{tier}/{revisionId}/chunks/{chunkId}")]
    [HttpHead("{parkId}/{locale}/{tier}/{revisionId}/chunks/{chunkId}")]
    public Task ChunkAsync([FromRoute] string parkId, [FromRoute] string locale, [FromRoute] string tier,
        [FromRoute] string revisionId, [FromRoute] string chunkId, [FromQuery] string platform = "",
        [FromQuery] string appVersion = "", [FromQuery] string capabilities = "catalog",
        CancellationToken cancellationToken = default) =>
        TransferAsync(RequestFor(parkId, locale, tier, platform, appVersion, capabilities), revisionId, chunkId, cancellationToken);

    private async Task TransferAsync(OfflinePackReadRequest request, string revisionId, string? chunkId,
        CancellationToken cancellationToken)
    {
        PrepareHeaders();
        await WithSessionAsync(request, revisionId, chunkId, cancellationToken, async (session, token) =>
        {
            if (session.Decision != OfflinePackReadDecision.Available || session.Bytes is not byte[] bytes
                || session.ContentType is not string type || session.Sha256 is not string sha)
            {
                Response.StatusCode = StatusCodes.Status404NotFound;
                return;
            }
            OfflinePackTransferPlan plan = OfflinePackTransferPlanner.Plan(bytes.LongLength, sha,
                HttpMethods.IsHead(Request.Method), Header(HeaderNames.Range), Header(HeaderNames.IfRange),
                Header(HeaderNames.IfNoneMatch));
            token.ThrowIfCancellationRequested();
            Response.StatusCode = plan.StatusCode;
            Response.Headers[HeaderNames.ETag] = plan.ETag;
            Response.Headers[HeaderNames.AcceptRanges] = "bytes";
            Response.Headers[HeaderNames.ContentEncoding] = "identity";
            if (plan.ContentRange is not null)
            {
                Response.Headers[HeaderNames.ContentRange] = plan.ContentRange;
            }
            Response.ContentType = type;
            Response.ContentLength = plan.ContentLength;
            if (plan.WriteBody)
            {
                await Response.Body.WriteAsync(bytes.AsMemory(checked((int)plan.Offset), checked((int)plan.ContentLength)),
                    token);
            }
        });
    }

    private async Task WithSessionAsync(OfflinePackReadRequest request, string? revisionId, string? chunkId,
        CancellationToken cancellationToken, Func<OfflinePackReadSession, CancellationToken, Task> write)
    {
        DateTimeOffset requestDeadline = DateTimeOffset.UtcNow.AddSeconds(15);
        using CancellationTokenSource timeout = CancellationTokenSource.CreateLinkedTokenSource(
            cancellationToken, HttpContext.RequestAborted);
        timeout.CancelAfter(TimeSpan.FromSeconds(15));
        OfflinePackReadSession? session = null;
        bool retained = false;
        try
        {
            session = await reads.OpenAsync(request, revisionId, chunkId, timeout.Token);
            if (session.Decision == OfflinePackReadDecision.Available)
            {
                DateTimeOffset end = session.ExpiresAtUtc < requestDeadline ? session.ExpiresAtUtc : requestDeadline;
                TimeSpan remaining = end - DateTimeOffset.UtcNow;
                if (remaining <= TimeSpan.Zero || timeout.IsCancellationRequested)
                {
                    Response.StatusCode = StatusCodes.Status503ServiceUnavailable;
                    return;
                }
                timeout.CancelAfter(remaining);
                // The callback is invoked by the HTTP server after response completion.
                // Do not release at controller return or on an uncertain aborted flow.
                // If the process crashes or completion is never observed, the durable
                // lock remains held and operator recovery must prove quiescence.
                OfflinePackReadSession owned = session;
                Response.OnCompleted(async () => await owned.DisposeAsync());
                retained = true;
            }
            using CancellationTokenRegistration abort = timeout.Token.Register(() =>
            {
                if (Response.HasStarted)
                {
                    HttpContext.Abort();
                }
            });
            timeout.Token.ThrowIfCancellationRequested();
            await write(session, timeout.Token);
            timeout.Token.ThrowIfCancellationRequested();
            await Response.CompleteAsync();
        }
        catch (OperationCanceledException)
        {
            AbortOrUnavailable();
        }
        catch (Exception) when (Response.HasStarted)
        {
            HttpContext.Abort();
            throw;
        }
        finally
        {
            if (!retained && session is not null)
            {
                await session.DisposeAsync();
            }
        }
    }

    private void PrepareHeaders()
    {
        Response.Headers[HeaderNames.CacheControl] = "no-store, no-transform";
        Response.Headers[HeaderNames.XContentTypeOptions] = "nosniff";
    }

    private void AbortOrUnavailable()
    {
        if (Response.HasStarted || HttpContext.RequestAborted.IsCancellationRequested)
        {
            HttpContext.Abort();
            return;
        }
        Response.Clear();
        PrepareHeaders();
        Response.StatusCode = StatusCodes.Status503ServiceUnavailable;
    }

    private string? Header(string name) => Request.Headers.TryGetValue(name, out Microsoft.Extensions.Primitives.StringValues value)
        ? value.ToString() : null;

    private static OfflinePackReadRequest RequestFor(string park, string locale, string tier, string platform,
        string version, string capabilities) =>
        new(park, locale, tier, platform, version, capabilities is not null && capabilities.Length <= 128
            ? capabilities.Split(',').ToHashSet(StringComparer.Ordinal) : new HashSet<string>());

    private static object Summary(OfflinePackReadRequest request, OfflinePackReadSession session)
    {
        if (session.Decision != OfflinePackReadDecision.Available || session.Artifact is not OfflinePackVerifiedArtifact artifact)
        {
            return new { parkId = request.ParkId, locale = request.Locale, tier = request.Tier, status = "onlineOnly" };
        }
        PackManifestV1 manifest = artifact.Manifest;
        OfflinePackBuildRequest current = artifact.Publication.Request;
        string prefix = $"mobile/offline-packs/{current.ParkId}/{current.Locale}/{current.Tier}/{current.RevisionId}";
        // Preserve the exact validated compatibility context for each subsequent request.
        // The suffix is appended AFTER the signed chunk id, never to the prefix itself.
        string query = QueryString.Create(new KeyValuePair<string, string?>[]
        {
            new("platform", request.Platform),
            new("appVersion", request.AppVersion),
            new("capabilities", string.Join(",", request.Capabilities.OrderBy(x => x, StringComparer.Ordinal)))
        }).ToString();
        return new
        {
            parkId = request.ParkId, locale = request.Locale, tier = request.Tier, status = "available",
            revisionId = current.RevisionId, revisionSequence = current.RevisionSequence,
            manifestUrl = prefix + "/manifest" + query, chunksUrlPrefix = prefix + "/chunks/",
            chunksUrlQuery = query,
            expiresAtUtc = manifest.ExpiresAtUtc, availabilityExpiresAtUtc = session.ExpiresAtUtc,
            totalTransferBytes = manifest.TotalTransferBytes,
            envelopeBytes = artifact.Publication.Envelope.Length, readiness = manifest.Readiness
        };
    }
}
