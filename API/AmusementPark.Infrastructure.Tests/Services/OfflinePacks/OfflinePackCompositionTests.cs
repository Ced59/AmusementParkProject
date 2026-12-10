using AmusementPark.Application.Features.BackgroundJobs.Ports;
using AmusementPark.Application.Features.OfflinePacks.Models;
using AmusementPark.Application.Features.OfflinePacks.Ports;
using AmusementPark.Application.Features.OfflinePacks.Services;
using AmusementPark.Infrastructure.Configuration.BackgroundJobs;
using AmusementPark.Infrastructure.Configuration.Images;
using AmusementPark.Infrastructure.Configuration.Mongo;
using AmusementPark.Infrastructure.DependencyInjection;
using Microsoft.Extensions.Configuration;
using Microsoft.Extensions.DependencyInjection;
using Xunit;

namespace AmusementPark.Infrastructure.Tests.Services.OfflinePacks;

public sealed class OfflinePackCompositionTests
{
    [Fact]
    public void MissingConfigurationDoesNotRegisterWorkerOrStorage()
    {
        ServiceCollection services = new ServiceCollection();
        services.AddOfflinePackGeneration(new ConfigurationBuilder().Build(), new MongoDbSettings(),
            new MinioImageStorageSettings(), new DurableBackgroundJobWorkerSettings());
        Assert.DoesNotContain(services, x => x.ServiceType == typeof(IDurableBackgroundJobHandler));
        Assert.DoesNotContain(services, x => x.ServiceType == typeof(IOfflinePackObjectStore));
        Assert.DoesNotContain(services, x => x.ServiceType == typeof(OfflinePackAdmissionService));
        OfflinePackGenerationPolicy policy = Assert.IsType<OfflinePackGenerationPolicy>(Assert.Single(services).ImplementationInstance);
        Assert.False(policy.Enabled);
    }

    [Fact]
    public void EnableWithoutOperationalPrerequisitesFailsClosed()
    {
        IConfigurationRoot configuration = new ConfigurationBuilder().AddInMemoryCollection(new Dictionary<string, string?>
        { ["OfflinePacks:Generation:Enabled"] = "true" }).Build();
        ServiceCollection services = new ServiceCollection();
        Assert.Throws<InvalidOperationException>(() => services.AddOfflinePackGeneration(configuration,
            new MongoDbSettings(), new MinioImageStorageSettings(), new DurableBackgroundJobWorkerSettings()));
        Assert.Empty(services);
    }
}
