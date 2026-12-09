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
/// Production registration remains disabled.</summary>
[ApiController]
[Route("mobile/offline-packs")]
[AllowAnonymous]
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
        using CancellationTokenSource timeout = Deadline(cancellationToken);
        try
        {
            await using OfflinePackReadSession session = await reads.OpenAsync(request, null, null, timeout.Token);
            if (!TrySetSessionDeadline(session, timeout))
            {
                Response.StatusCode = StatusCodes.Status503ServiceUnavailable;
                return;
            }
            object[] items = session.Decision == OfflinePackReadDecision.Hidden
                ? Array.Empty<object>() : new[] { Summary(request, session) };
            await Response.WriteAsJsonAsync(new { items, nextPage = page < parks.Count ? (int?)(page + 1) : null },
                cancellationToken: timeout.Token);
            await Response.Body.FlushAsync(timeout.Token);
        }
        catch (OperationCanceledException)
        {
            AbortOrUnavailable();
        }
    }

    [HttpGet("{parkId}/{locale}/{tier}/readiness")]
    public async Task ReadinessAsync([FromRoute] string parkId, [FromRoute] string locale, [FromRoute] string tier,
        [FromQuery] string platform = "", [FromQuery] string appVersion = "", [FromQuery] string capabilities = "catalog",
        CancellationToken cancellationToken = default)
    {
        PrepareHeaders();
        OfflinePackReadRequest request = RequestFor(parkId, locale, tier, platform, appVersion, capabilities);
        using CancellationTokenSource timeout = Deadline(cancellationToken);
        try
        {
            await using OfflinePackReadSession session = await reads.OpenAsync(request, null, null, timeout.Token);
            if (session.Decision == OfflinePackReadDecision.Hidden)
            {
                Response.StatusCode = StatusCodes.Status404NotFound;
                return;
            }
            if (!TrySetSessionDeadline(session, timeout))
            {
                Response.StatusCode = StatusCodes.Status503ServiceUnavailable;
                return;
            }
            await Response.WriteAsJsonAsync(Summary(request, session), cancellationToken: timeout.Token);
            await Response.Body.FlushAsync(timeout.Token);
        }
        catch (OperationCanceledException)
        {
            AbortOrUnavailable();
        }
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
        using CancellationTokenSource timeout = Deadline(cancellationToken);
        try
        {
            await using OfflinePackReadSession session = await reads.OpenAsync(request, revisionId, chunkId, timeout.Token);
            if (session.Decision != OfflinePackReadDecision.Available || session.Bytes is not byte[] bytes
                || session.ContentType is not string type || session.Sha256 is not string sha)
            {
                Response.StatusCode = StatusCodes.Status404NotFound;
                return;
            }
            if (!TrySetSessionDeadline(session, timeout))
            {
                Response.StatusCode = StatusCodes.Status503ServiceUnavailable;
                return;
            }
            OfflinePackTransferPlan plan = OfflinePackTransferPlanner.Plan(bytes.LongLength, sha,
                HttpMethods.IsHead(Request.Method), Header(HeaderNames.Range), Header(HeaderNames.IfRange),
                Header(HeaderNames.IfNoneMatch));
            timeout.Token.ThrowIfCancellationRequested();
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
                    timeout.Token);
                await Response.Body.FlushAsync(timeout.Token);
            }
        }
        catch (OperationCanceledException)
        {
            AbortOrUnavailable();
        }
    }

    private void PrepareHeaders()
    {
        Response.Headers[HeaderNames.CacheControl] = "no-store, no-transform";
        Response.Headers[HeaderNames.XContentTypeOptions] = "nosniff";
    }

    private CancellationTokenSource Deadline(CancellationToken token)
    {
        CancellationTokenSource timeout = CancellationTokenSource.CreateLinkedTokenSource(token, HttpContext.RequestAborted);
        timeout.CancelAfter(TimeSpan.FromSeconds(15));
        return timeout;
    }

    private static bool TrySetSessionDeadline(OfflinePackReadSession session, CancellationTokenSource timeout)
    {
        if (session.Decision != OfflinePackReadDecision.Available)
        {
            return true;
        }
        TimeSpan remaining = session.ExpiresAtUtc - DateTimeOffset.UtcNow;
        if (remaining <= TimeSpan.Zero || timeout.IsCancellationRequested)
        {
            return false;
        }
        timeout.CancelAfter(remaining < TimeSpan.FromSeconds(10) ? remaining : TimeSpan.FromSeconds(10));
        return true;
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
        return new
        {
            parkId = request.ParkId, locale = request.Locale, tier = request.Tier, status = "available",
            revisionId = current.RevisionId, revisionSequence = current.RevisionSequence,
            manifestUrl = prefix + "/manifest", chunksUrlPrefix = prefix + "/chunks/",
            expiresAtUtc = manifest.ExpiresAtUtc, availabilityExpiresAtUtc = session.ExpiresAtUtc,
            totalTransferBytes = manifest.TotalTransferBytes,
            envelopeBytes = artifact.Publication.Envelope.Length, readiness = manifest.Readiness
        };
    }
}
