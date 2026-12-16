using System.Security.Cryptography;
using System.Text;
using AmusementPark.Application.Features.OfflinePacks.Models;
using AmusementPark.Application.Features.OfflinePacks.Ports;
using AmusementPark.Application.Features.OfflinePacks.Services;
using Microsoft.AspNetCore.Mvc;
using Microsoft.AspNetCore.Mvc.Filters;

namespace AmusementPark.WebAPI.Controllers;

/// <summary>Single API process, bounded single-use challenges. No account cookie, bearer
/// token, shared app secret or key supplied by the request can grant access.</summary>
public sealed class OfflinePackDeviceAccess(IHostEnvironment environment, OfflinePackDeviceGrant? grant = null,
    TimeProvider? timeProvider = null) : IAuthorizationFilter
{
    private const string Challenge = "X-APF-Pack-Challenge";
    private const string Proof = "X-APF-Pack-Proof";
    private static readonly TimeSpan Lifetime = TimeSpan.FromSeconds(15);
    private readonly Dictionary<string, long> pending = new(StringComparer.Ordinal);
    private readonly TimeProvider clock = timeProvider ?? TimeProvider.System;

    public void OnAuthorization(AuthorizationFilterContext context)
    {
        HttpContext http = context.HttpContext;
        if (grant is null && (environment.IsStaging() ||
            http.RequestServices.GetRequiredService<IOfflinePackReadService>() is DisabledOfflinePackReadService))
        {
            return;
        }

        HttpRequest request = http.Request;
        http.Response.Headers.CacheControl = "no-store, no-transform";
        http.Response.Headers.XContentTypeOptions = "nosniff";
        context.Result = new NotFoundResult();
        if (grant is null || !environment.IsProduction() || !Active() || !InScope(request, grant))
        {
            return;
        }

        if (!request.Headers.ContainsKey(Challenge) && !request.Headers.ContainsKey(Proof))
        {
            string? nonce = Issue();
            if (nonce is null)
            {
                return;
            }
            http.Response.Headers[Challenge] = nonce;
            http.Response.Headers.WWWAuthenticate = "APF-Device";
            context.Result = new UnauthorizedResult();
            return;
        }

        string token = request.Headers[Challenge].ToString();
        string proof = request.Headers[Proof].ToString();
        if (token.Length != 64 || proof.Length is < 16 or > 144 || !Consume(token))
        {
            return;
        }
        string message = string.Join("\n", "apf-dev-pack-v1", token, request.Method,
            request.Path.Value + request.QueryString.Value, request.Headers.Range.ToString(),
            request.Headers.IfRange.ToString(), request.Headers.IfNoneMatch.ToString());
        try
        {
            using ECDsa key = ECDsa.Create();
            key.ImportSubjectPublicKeyInfo(Convert.FromBase64String(grant.PublicKeySpki), out _);
            if (key.VerifyData(Encoding.UTF8.GetBytes(message), Convert.FromHexString(proof),
                HashAlgorithmName.SHA256, DSASignatureFormat.Rfc3279DerSequence) && Active())
            {
                context.Result = null;
            }
        }
        catch (Exception error) when (error is FormatException or CryptographicException)
        {
            // Invalid proof. Do not log request headers.
        }
    }

    private bool Active()
    {
        DateTimeOffset now = clock.GetUtcNow();
        return grant is not null && now >= grant.ValidFromUtc && grant.ExpiresAtUtc - now > Lifetime;
    }

    private static bool InScope(HttpRequest request, OfflinePackDeviceGrant device)
    {
        if (request.Method is not ("GET" or "HEAD"))
        {
            return false;
        }
        string query = $"?platform=android&appVersion={device.AppVersion}&capabilities=catalog";
        if (request.Path.Value == "/mobile/offline-packs/catalogue")
        {
            return request.Method == "GET" && request.QueryString.Value == query + "&locale=fr&tier=essential&page=1";
        }
        return request.Path.Value?.StartsWith($"/mobile/offline-packs/{device.ParkId}/fr/essential/",
            StringComparison.Ordinal) == true && request.QueryString.Value == query;
    }

    private string? Issue()
    {
        lock (pending)
        {
            long now = clock.GetTimestamp();
            foreach (string key in pending.Where(x => clock.GetElapsedTime(x.Value, now) >= Lifetime)
                         .Select(x => x.Key).ToArray())
            {
                pending.Remove(key);
            }
            if (pending.Count >= 128)
            {
                return null;
            }
            string token = Convert.ToHexStringLower(RandomNumberGenerator.GetBytes(32));
            return pending.TryAdd(token, now) ? token : null;
        }
    }

    private bool Consume(string token)
    {
        lock (pending)
        {
            if (!pending.Remove(token, out long issued))
            {
                return false;
            }
            TimeSpan age = clock.GetElapsedTime(issued);
            return age >= TimeSpan.Zero && age < Lifetime;
        }
    }
}
