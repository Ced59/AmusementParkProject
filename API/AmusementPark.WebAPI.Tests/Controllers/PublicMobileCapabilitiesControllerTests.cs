using System.Text.Json;
using AmusementPark.Application.Features.FeatureFlags.Models;
using AmusementPark.Application.Features.FeatureFlags.Ports;
using AmusementPark.Application.Features.FeatureFlags.Services;
using AmusementPark.Application.Features.LiveData.Ports;
using AmusementPark.WebAPI.Contracts.FeatureFlags;
using AmusementPark.WebAPI.Controllers;
using Microsoft.AspNetCore.Http;
using Microsoft.AspNetCore.Mvc;
using Microsoft.Extensions.Configuration;
using Moq;
using Xunit;

namespace AmusementPark.WebAPI.Tests.Controllers;

public sealed class PublicMobileCapabilitiesControllerTests
{
    [Fact]
    public async Task DisabledPolicy_ShouldKeepLegacyCatalogueAndAvoidFlagEvaluation()
    {
        Mock<IFeatureFlagEvaluator> evaluator = new Mock<IFeatureFlagEvaluator>(MockBehavior.Strict);
        PublicMobileCapabilitiesController controller = CreateController(evaluator, new Dictionary<string, string?>
        {
            ["MobileCapabilities:Maintenance"] = "true",
            ["MobileCapabilities:CatalogEnabled"] = "false",
            ["MobileCapabilities:MaximumPackSchema"] = "invalid",
            ["MobileCapabilities:TtlSeconds"] = "invalid",
        });

        PublicMobileCapabilitiesDto result = Read(await controller.GetAsync());
        Assert.Equal(1, result.ContractVersion);
        Assert.True(result.CatalogEnabled);
        Assert.False(result.Maintenance);
        Assert.Empty(result.Flags);
        Assert.Equal(60, result.TtlSeconds);
        Assert.Equal("private, max-age=60, must-revalidate", controller.Response.Headers.CacheControl.ToString());
        evaluator.VerifyNoOtherCalls();

        string tag = controller.Response.Headers.ETag.ToString();
        Assert.Matches("^\"[0-9A-F]{64}\"$", tag);
        controller.Request.Headers.IfNoneMatch = tag;
        Assert.Equal(304, Assert.IsType<StatusCodeResult>(await controller.GetAsync()).StatusCode);
        Assert.Equal(tag, controller.Response.Headers.ETag.ToString());
    }

    [Fact]
    public async Task EnabledPolicy_ShouldExposeOnlyExistingPublicFlagsAndChangeValidator()
    {
        Mock<IFeatureFlagEvaluator> evaluator = new Mock<IFeatureFlagEvaluator>(MockBehavior.Strict);
        evaluator.Setup(value => value.EvaluateAsync(FeatureFlagKeys.LivePublicExperience, CancellationToken.None))
            .ReturnsAsync(new FeatureFlagEvaluation(FeatureFlagKeys.LivePublicExperience, true, FeatureFlagEvaluationSource.Default, 0));
        Dictionary<string, string?> settings = new Dictionary<string, string?>
        {
            ["MobileCapabilities:Enabled"] = "true",
            ["MobileCapabilities:Maintenance"] = "true",
            ["MobileCapabilities:CatalogEnabled"] = "false",
            ["MobileCapabilities:MinimumAppVersion"] = "0.1.4",
            ["MobileCapabilities:MaximumPackSchema"] = "2",
            ["MobileCapabilities:TtlSeconds"] = "120",
        };
        PublicMobileCapabilitiesController controller = CreateController(evaluator, settings);
        PublicMobileCapabilitiesDto result = Read(await controller.GetAsync());
        Assert.True(result.Maintenance);
        Assert.False(result.CatalogEnabled);
        Assert.Equal("0.1.4", result.MinimumAppVersion);
        Assert.Equal(2, result.MaximumPackSchema);
        Assert.Equal(120, result.TtlSeconds);
        PublicFeatureCapabilityDto flag = Assert.Single(result.Flags);
        Assert.Equal(FeatureFlagKeys.LivePublicExperience, flag.Key);
        // Existing reader still requires the live public data source and polling target.
        Assert.False(flag.IsEnabled);

        settings["MobileCapabilities:Maintenance"] = "false";
        PublicMobileCapabilitiesController updated = CreateController(evaluator, settings);
        updated.Request.Headers.IfNoneMatch = controller.Response.Headers.ETag;
        Assert.False(Read(await updated.GetAsync()).Maintenance);
        Assert.NotEqual(controller.Response.Headers.ETag.ToString(), updated.Response.Headers.ETag.ToString());
    }

    [Theory]
    [InlineData("MinimumAppVersion", "invalid")]
    [InlineData("TtlSeconds", "601")]
    [InlineData("MaximumPackSchema", "0")]
    public async Task InvalidPolicy_ShouldNotBeCacheable(string key, string value)
    {
        Mock<IFeatureFlagEvaluator> evaluator = new Mock<IFeatureFlagEvaluator>(MockBehavior.Strict);
        PublicMobileCapabilitiesController controller = CreateController(evaluator, new Dictionary<string, string?>
        {
            ["MobileCapabilities:Enabled"] = "true",
            [$"MobileCapabilities:{key}"] = value,
        });
        Assert.Equal(503, Assert.IsType<StatusCodeResult>(await controller.GetAsync()).StatusCode);
        Assert.Equal("no-store", controller.Response.Headers.CacheControl.ToString());
        evaluator.VerifyNoOtherCalls();
    }

    private static PublicMobileCapabilitiesDto Read(IActionResult action)
    {
        FileContentResult file = Assert.IsType<FileContentResult>(action);
        Assert.Equal("application/json", file.ContentType);
        return JsonSerializer.Deserialize<PublicMobileCapabilitiesDto>(file.FileContents, JsonSerializerOptions.Web)!;
    }

    private static PublicMobileCapabilitiesController CreateController(
        Mock<IFeatureFlagEvaluator> evaluator, Dictionary<string, string?> settings)
    {
        PublicFeatureCapabilityReader reader = new PublicFeatureCapabilityReader(
            new FeatureFlagCatalog(), evaluator.Object, new Mock<ILiveDataSourceCatalog>().Object);
        IConfiguration configuration = new ConfigurationBuilder().AddInMemoryCollection(settings).Build();
        return new PublicMobileCapabilitiesController(reader, configuration)
        {
            ControllerContext = new ControllerContext { HttpContext = new DefaultHttpContext() },
        };
    }
}
