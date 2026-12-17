using System.Net;
using AmusementPark.Application.Features.OfflinePacks.Ports;
using AmusementPark.WebAPI.Controllers;
using Microsoft.AspNetCore.Builder;
using Microsoft.AspNetCore.Hosting;
using Microsoft.Extensions.DependencyInjection;
using Xunit;

namespace AmusementPark.WebAPI.Tests.Controllers;

/// <summary>Actual loopback Kestrel fixture for the strict pilot wire format.</summary>
public sealed class PilotAuthoritiesHttpTests
{
    private const string Nonce = "AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA";

    [Fact]
    public async Task ExactEnvelopeHeadersAndFailClosedStates()
    {
        using CancellationTokenSource timeout = new(TimeSpan.FromSeconds(30));
        CancellationToken ct = timeout.Token;
        PilotAuthorityFixtureService service = new();
        WebApplicationBuilder builder = WebApplication.CreateBuilder(new WebApplicationOptions
        {
            ApplicationName = typeof(PilotAuthoritiesController).Assembly.GetName().Name!,
            EnvironmentName = "Production"
        });
        builder.WebHost.UseKestrel().UseUrls("http://127.0.0.1:0");
        builder.Services.AddControllers().AddApplicationPart(typeof(PilotAuthoritiesController).Assembly);
        builder.Services.AddSingleton<IPilotAuthorityService>(service);
        await using WebApplication app = builder.Build();
        app.MapControllers();
        await app.StartAsync(ct);
        using HttpClient client = new() { BaseAddress = new Uri(app.Urls.Single()) };

        foreach (string route in new[] { "mobile/pilot-utc/v1", "mobile/pilot-withdrawals/v1" })
        {
            using HttpResponseMessage response = await client.GetAsync(
                route + "?nonce=" + Nonce, ct);
            Assert.Equal(HttpStatusCode.OK, response.StatusCode);
            Assert.Equal("application/json", response.Content.Headers.ContentType?.ToString());
            Assert.Equal("no-store", Assert.Single(response.Headers.GetValues("Cache-Control")));
            Assert.Equal("{\"payloadBase64Url\":\"cGF5bG9hZA\",\"signatureBase64Url\":\"c2lnbmF0dXJl\"}",
                await response.Content.ReadAsStringAsync(ct));

            foreach (string query in new[]
            {
                "", "?nonce=short", "?nonce=" + Nonce + "&nonce=" + Nonce,
                "?nonce=" + Nonce + "&extra=1", "?other=" + Nonce
            })
            {
                using HttpResponseMessage invalid = await client.GetAsync(route + query, ct);
                Assert.Equal(HttpStatusCode.BadRequest, invalid.StatusCode);
                Assert.Equal("no-store", Assert.Single(invalid.Headers.GetValues("Cache-Control")));
            }
        }

        service.Enabled = false;
        using HttpResponseMessage disabled = await client.GetAsync(
            "mobile/pilot-utc/v1?nonce=" + Nonce, ct);
        Assert.Equal(HttpStatusCode.NotFound, disabled.StatusCode);
        Assert.Equal("no-store", Assert.Single(disabled.Headers.GetValues("Cache-Control")));
    }
}
