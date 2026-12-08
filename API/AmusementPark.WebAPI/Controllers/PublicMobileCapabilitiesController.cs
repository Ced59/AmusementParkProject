using System.Security.Cryptography;
using System.Text.Json;
using AmusementPark.Application.Features.FeatureFlags.Results;
using AmusementPark.Application.Features.FeatureFlags.Services;
using AmusementPark.WebAPI.Configuration;
using AmusementPark.WebAPI.Contracts.FeatureFlags;
using AmusementPark.WebAPI.Mappers;
using Microsoft.AspNetCore.Authorization;
using Microsoft.AspNetCore.Mvc;

namespace AmusementPark.WebAPI.Controllers;

[ApiController]
[Route("public/mobile-capabilities")]
[AllowAnonymous]
public sealed class PublicMobileCapabilitiesController : ControllerBase
{
    private readonly PublicFeatureCapabilityReader reader;
    private readonly IConfiguration configuration;

    public PublicMobileCapabilitiesController(
        PublicFeatureCapabilityReader reader,
        IConfiguration configuration)
    {
        this.reader = reader;
        this.configuration = configuration;
    }

    [HttpGet]
    [ProducesResponseType(typeof(PublicMobileCapabilitiesDto), StatusCodes.Status200OK)]
    [ProducesResponseType(StatusCodes.Status304NotModified)]
    [ProducesResponseType(StatusCodes.Status503ServiceUnavailable)]
    public async Task<IActionResult> GetAsync(CancellationToken cancellationToken = default)
    {
        // Errors must never become cacheable. Do not change the separate Web endpoint.
        this.Response.Headers.CacheControl = "no-store";
        MobileCapabilitiesSettings settings;
        try
        {
            IConfigurationSection section = this.configuration.GetSection(MobileCapabilitiesSettings.SectionName);
            settings = section.GetValue<bool>(nameof(MobileCapabilitiesSettings.Enabled))
                ? section.Get<MobileCapabilitiesSettings>() ?? new MobileCapabilitiesSettings()
                : new MobileCapabilitiesSettings();
        }
        catch (InvalidOperationException)
        {
            return this.StatusCode(StatusCodes.Status503ServiceUnavailable);
        }

        if (!settings.IsValid())
        {
            return this.StatusCode(StatusCodes.Status503ServiceUnavailable);
        }

        PublicFeatureCapabilityDto[] flags = Array.Empty<PublicFeatureCapabilityDto>();
        if (settings.Enabled)
        {
            IReadOnlyCollection<PublicFeatureCapabilityResult> publicFlags =
                await this.reader.ReadAsync(cancellationToken);
            flags = publicFlags.OrderBy(static flag => flag.Key, StringComparer.Ordinal)
                .Select(static flag => flag.ToHttp()).ToArray();
        }

        PublicMobileCapabilitiesDto policy = new PublicMobileCapabilitiesDto(
            1, settings.MinimumAppVersion, settings.MinimumPackSchema,
            settings.MaximumPackSchema, settings.Maintenance,
            settings.CatalogEnabled, settings.TtlSeconds, flags);
        // Hash exactly the representation returned, not internal state or identifiers.
        byte[] representation = JsonSerializer.SerializeToUtf8Bytes(policy, JsonSerializerOptions.Web);
        string entityTag = "\"" + Convert.ToHexString(SHA256.HashData(representation)) + "\"";
        this.Response.Headers.ETag = entityTag;
        this.Response.Headers.CacheControl = $"private, max-age={settings.TtlSeconds}, must-revalidate";

        if (string.Equals(this.Request.Headers.IfNoneMatch.ToString(), entityTag, StringComparison.Ordinal))
        {
            return this.StatusCode(StatusCodes.Status304NotModified);
        }

        return this.File(representation, "application/json");
    }
}
