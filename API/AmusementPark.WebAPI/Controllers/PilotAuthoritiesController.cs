using System.Text;
using AmusementPark.Application.Features.OfflinePacks.Models;
using AmusementPark.Application.Features.OfflinePacks.Ports;
using AmusementPark.Application.Features.OfflinePacks.Services;
using AmusementPark.WebAPI.RateLimiting;
using Microsoft.AspNetCore.Authorization;
using Microsoft.AspNetCore.Http;
using Microsoft.AspNetCore.Mvc;
using Microsoft.AspNetCore.OutputCaching;
using Microsoft.AspNetCore.RateLimiting;
using Microsoft.Net.Http.Headers;

namespace AmusementPark.WebAPI.Controllers;

/// <summary>Anonymous nonce-only pilot authorities, served on the existing
/// public API host under /api/mobile/pilot-utc/v1 and
/// /api/mobile/pilot-withdrawals/v1 (owner decision 2026-12-17, option A: no
/// dedicated pilot host; distinct P-256 keys remain mandatory). Exactly one
/// canonical nonce query parameter; strict two-field JSON envelope; no-store;
/// disabled or unprovisioned authorities answer 404 (fail closed).</summary>
[ApiController]
[AllowAnonymous]
[ResponseCache(NoStore = true, Location = ResponseCacheLocation.None)]
[OutputCache(NoStore = true)]
[EnableRateLimiting(RateLimitPolicyNames.PilotAuthorities)]
public sealed class PilotAuthoritiesController(IPilotAuthorityService authorities) : ControllerBase
{
    [HttpGet("mobile/pilot-utc/v1")]
    public Task UtcAsync(CancellationToken cancellationToken) =>
        RespondAsync(authorities.SignUtcAsync, cancellationToken);

    [HttpGet("mobile/pilot-withdrawals/v1")]
    public Task WithdrawalsAsync(CancellationToken cancellationToken) =>
        RespondAsync(authorities.SignWithdrawalsAsync, cancellationToken);

    private async Task RespondAsync(
        Func<string, CancellationToken, Task<PilotAuthorityEnvelope?>> sign,
        CancellationToken cancellationToken)
    {
        Response.Headers[HeaderNames.CacheControl] = "no-store";
        Response.Headers[HeaderNames.XContentTypeOptions] = "nosniff";
        if (!TryReadNonce(out string nonce))
        {
            Response.StatusCode = StatusCodes.Status400BadRequest;
            return;
        }
        PilotAuthorityEnvelope? envelope;
        try
        {
            envelope = await sign(nonce, cancellationToken);
        }
        catch (OperationCanceledException)
        {
            throw;
        }
        catch (Exception)
        {
            // Signing or mounted-material failure: fail closed, no detail.
            Response.StatusCode = StatusCodes.Status503ServiceUnavailable;
            return;
        }
        if (envelope is null)
        {
            Response.StatusCode = StatusCodes.Status404NotFound;
            return;
        }
        byte[] body = Encoding.ASCII.GetBytes(
            "{\"payloadBase64Url\":\"" + envelope.PayloadBase64Url
            + "\",\"signatureBase64Url\":\"" + envelope.SignatureBase64Url + "\"}");
        Response.StatusCode = StatusCodes.Status200OK;
        Response.ContentType = "application/json";
        Response.ContentLength = body.Length;
        await Response.Body.WriteAsync(body, cancellationToken);
    }

    private bool TryReadNonce(out string nonce)
    {
        nonce = "";
        if (Request.Query.Count != 1
            || !Request.Query.TryGetValue("nonce", out Microsoft.Extensions.Primitives.StringValues values)
            || values.Count != 1)
        {
            return false;
        }
        nonce = values[0] ?? "";
        return PilotAuthorityPayloads.IsCanonicalNonce(nonce);
    }
}
