using AmusementPark.Application.Features.OfflinePacks.Ports;
using AmusementPark.Application.Features.OfflinePacks.Services;
using AmusementPark.Infrastructure.DependencyInjection;
using Microsoft.Extensions.Configuration;
using Microsoft.Extensions.DependencyInjection;
using Xunit;

namespace AmusementPark.Infrastructure.Tests.Services.OfflinePacks;

public sealed class OfflinePackServingCompositionTests
{
    [Fact]
    public void MissingSettingsRegistersOnlyDisabledServingService()
    {
        ServiceCollection services = new();
        services.AddOfflinePackPilotServing(new ConfigurationBuilder().Build(), isolatedStaging: false);
        ServiceDescriptor descriptor = Assert.Single(services);
        Assert.Equal(typeof(IOfflinePackReadService), descriptor.ServiceType);
        Assert.Equal(typeof(DisabledOfflinePackReadService), descriptor.ImplementationType);
    }

    [Theory]
    [InlineData(false)]
    [InlineData(true)]
    public void ExplicitEnableWithoutQualifiedStagingConfigurationFailsBeforeRegistration(bool isolatedStaging)
    {
        IConfigurationRoot settings = new ConfigurationBuilder().AddInMemoryCollection(new Dictionary<string, string?>
        {
            ["OfflinePacks:Serving:Enabled"] = "true"
        }).Build();
        ServiceCollection services = new();
        Assert.Throws<InvalidOperationException>(() => services.AddOfflinePackPilotServing(settings, isolatedStaging));
        Assert.Empty(services);
    }
}
