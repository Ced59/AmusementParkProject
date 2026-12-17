using AmusementPark.Application.Features.BackgroundJobs.Ports;
using AmusementPark.Application.Features.OfflinePacks.Models;
using AmusementPark.Application.Features.OfflinePacks.Ports;
using AmusementPark.Application.Features.OfflinePacks.Services;
using AmusementPark.Infrastructure.Configuration.BackgroundJobs;
using AmusementPark.Infrastructure.Configuration.Images;
using AmusementPark.Infrastructure.Configuration.Mongo;
using AmusementPark.Infrastructure.DependencyInjection;
using AmusementPark.Infrastructure.Services.OfflinePacks;
using Microsoft.Extensions.Configuration;
using Microsoft.Extensions.DependencyInjection;
using Microsoft.Extensions.Hosting;
using Xunit;

namespace AmusementPark.Infrastructure.Tests.Services.OfflinePacks;

public sealed class OfflinePackCompositionTests
{
    [Fact]
    public void CleanupCannotRunFromOrdinaryConfigurationOrByReusingAWriter()
    {
        const string prefix = "OfflinePacks:Generation:";
        Dictionary<string, string?> settings = new()
        {
            [prefix + "Enabled"] = "true", [prefix + "CleanupEnabled"] = "true",
            [prefix + "PrebuildParkId"] = "fixture", [prefix + "AdmissionMaintenanceEnabled"] = "true",
            [prefix + "CleanupAccessKey"] = "writer", [prefix + "StorageAccessKey"] = "writer",
            [prefix + "CleanupSecretKey"] = "cleanup-secret", [prefix + "StorageSecretKey"] = "writer-secret",
            [prefix + "OperationalPrerequisitesVerified"] = "true", [prefix + "ClockTrusted"] = "true",
            [prefix + "AppVersion"] = "0.2.4", [prefix + "ApprovalMongoUrl"] = "mongodb://approval",
            [prefix + "ApprovalDatabaseName"] = "approval", [prefix + "StorageEndpoint"] = "fixture",
            [prefix + "StorageBucket"] = "packs", [prefix + "SigningKeyId"] = "fixture",
            [prefix + "SigningKeyPath"] = Path.GetFullPath("fixture.der"),
            [prefix + "TrustRegistryPath"] = Path.GetFullPath("trust.json")
        };
        foreach (string account in new[] { "writer", "maintenance" })
        {
            settings[prefix + "CleanupAccessKey"] = account;
            ServiceCollection services = new();
            IConfiguration configuration = new ConfigurationBuilder().AddInMemoryCollection(settings).Build();
            Assert.Throws<InvalidOperationException>(() => services.AddOfflinePackGeneration(configuration,
                new MongoDbSettings { OfflinePackSourceFenceEnabled = true }, new MinioImageStorageSettings(),
                new DurableBackgroundJobWorkerSettings()));
            Assert.Empty(services);
        }
    }

    [Fact]
    public void MissingConfigurationDoesNotRegisterWorkerOrStorage()
    {
        ServiceCollection services = new ServiceCollection();
        services.AddOfflinePackGeneration(new ConfigurationBuilder().Build(), new MongoDbSettings(),
            new MinioImageStorageSettings(), new DurableBackgroundJobWorkerSettings());
        Assert.DoesNotContain(services, x => x.ServiceType == typeof(IDurableBackgroundJobHandler));
        Assert.DoesNotContain(services, x => x.ServiceType == typeof(IOfflinePackObjectStore));
        Assert.DoesNotContain(services, x => x.ServiceType == typeof(OfflinePackCleanupService));
        Assert.DoesNotContain(services, x => x.ServiceType == typeof(OfflinePackAdmissionService));
        Assert.DoesNotContain(services, x => x.ImplementationType == typeof(OfflinePackAdmissionMaintenanceBackgroundService));
        OfflinePackGenerationPolicy policy = Assert.IsType<OfflinePackGenerationPolicy>(Assert.Single(services).ImplementationInstance);
        Assert.False(policy.Enabled);
    }

    [Fact]
    public void MaintenanceWithoutGenerationFailsClosed()
    {
        IConfigurationRoot configuration = new ConfigurationBuilder().AddInMemoryCollection(new Dictionary<string, string?>
        { ["OfflinePacks:Generation:AdmissionMaintenanceEnabled"] = "true" }).Build();
        ServiceCollection services = new();
        Assert.Throws<InvalidOperationException>(() => services.AddOfflinePackGeneration(configuration,
            new MongoDbSettings(), new MinioImageStorageSettings(), new DurableBackgroundJobWorkerSettings()));
        Assert.Empty(services);
    }

    [Theory]
    [InlineData(false, "")]
    [InlineData(true, "")]
    [InlineData(true, "fixture-park")]
    [InlineData(false, "fixture-park")]
    [InlineData(true, "a,b")]
    public void QualifiedGenerationRegistersMaintenanceOnlyWhenExplicitlyEnabled(bool maintenance, string parkId)
    {
        const string prefix = "OfflinePacks:Generation:";
        IConfigurationRoot configuration = new ConfigurationBuilder().AddInMemoryCollection(new Dictionary<string, string?>
        {
            [prefix + "Enabled"] = "true",
            [prefix + "OperationalPrerequisitesVerified"] = "true",
            [prefix + "ClockTrusted"] = "true",
            [prefix + "AdmissionMaintenanceEnabled"] = maintenance.ToString(),
            [prefix + "PrebuildParkId"] = parkId,
            [prefix + "AppVersion"] = "0.2.5",
            [prefix + "ApprovalMongoUrl"] = "mongodb://fixture-approval",
            [prefix + "ApprovalDatabaseName"] = "fixture-approvals",
            [prefix + "StorageEndpoint"] = "fixture-minio",
            [prefix + "StorageAccessKey"] = "fixture-pack-user",
            [prefix + "StorageSecretKey"] = "fixture-only",
            [prefix + "StorageBucket"] = "fixture-packs",
            [prefix + "SigningKeyId"] = "fixture-key",
            [prefix + "SigningKeyPath"] = Path.GetFullPath("fixture-signing.key"),
            [prefix + "TrustRegistryPath"] = Path.GetFullPath("fixture-trust.json")
        }).Build();
        ServiceCollection services = new();
        if (parkId != "" && (!maintenance || parkId == "a,b"))
        {
            Assert.Throws<InvalidOperationException>(() => services.AddOfflinePackGeneration(configuration,
                new MongoDbSettings { Url = "mongodb://fixture-runtime" }, new MinioImageStorageSettings(),
                new DurableBackgroundJobWorkerSettings()));
            Assert.Empty(services);
            return;
        }
        services.AddOfflinePackGeneration(configuration, new MongoDbSettings { Url = "mongodb://fixture-runtime" },
            new MinioImageStorageSettings(), new DurableBackgroundJobWorkerSettings());
        Assert.Equal(parkId != "", services.Any(x => x.ServiceType == typeof(OfflinePackPrebuildService)));
        Assert.Equal(parkId != "", services.Any(x => x.ServiceType == typeof(IOfflinePackDemandApprovalReader)));
        if (parkId != "")
        {
            Assert.Equal(new OfflinePackDemandRequest(parkId, "fr", "essential"),
                Assert.Single(services, x => x.ServiceType == typeof(OfflinePackDemandRequest)).ImplementationInstance);
        }
        Assert.Equal(maintenance ? 1 : 0, services.Count(x => x.ServiceType == typeof(IHostedService)
            && x.ImplementationType == typeof(OfflinePackAdmissionMaintenanceBackgroundService)));
    }

    [Theory]
    [InlineData(false)]
    [InlineData(true)]
    public void EnabledGenerationIsDormantOnlyWhenWorkerDisabled(bool workerEnabled)
    {
        const string prefix = "OfflinePacks:Generation:";
        IConfigurationRoot configuration = new ConfigurationBuilder().AddInMemoryCollection(new Dictionary<string, string?>
        {
            [prefix + "Enabled"] = "true",
            [prefix + "OperationalPrerequisitesVerified"] = "true",
            [prefix + "ClockTrusted"] = "true",
            [prefix + "AdmissionMaintenanceEnabled"] = "true",
            [prefix + "PrebuildParkId"] = "fixture-park",
            [prefix + "AppVersion"] = "0.2.4",
            [prefix + "ApprovalMongoUrl"] = "mongodb://fixture-approval",
            [prefix + "ApprovalDatabaseName"] = "fixture-approvals",
            [prefix + "StorageEndpoint"] = "fixture-minio",
            [prefix + "StorageAccessKey"] = "fixture-pack-user",
            [prefix + "StorageSecretKey"] = "fixture-only",
            [prefix + "StorageBucket"] = "fixture-packs",
            [prefix + "SigningKeyId"] = "fixture-key",
            [prefix + "SigningKeyPath"] = Path.GetFullPath("fixture-signing.key"),
            [prefix + "TrustRegistryPath"] = Path.GetFullPath("fixture-trust.json")
        }).Build();
        ServiceCollection services = new();
        services.AddOfflinePackGeneration(configuration, new MongoDbSettings { Url = "mongodb://fixture-runtime" },
            new MinioImageStorageSettings(),
            new DurableBackgroundJobWorkerSettings { Enabled = workerEnabled });
        OfflinePackGenerationPolicy policy = Assert.IsType<OfflinePackGenerationPolicy>(
            Assert.Single(services, x => x.ServiceType == typeof(OfflinePackGenerationPolicy)).ImplementationInstance);
        Assert.Equal(workerEnabled, policy.Enabled);
        Assert.Equal(workerEnabled, services.Any(x => x.ServiceType == typeof(IDurableBackgroundJobHandler)));
        Assert.Equal(workerEnabled, services.Any(x => x.ServiceType == typeof(IOfflinePackObjectStore)));
        Assert.Equal(workerEnabled ? 1 : 0, services.Count(x => x.ServiceType == typeof(IHostedService)
            && x.ImplementationType == typeof(OfflinePackAdmissionMaintenanceBackgroundService)));
        Assert.Equal(workerEnabled ? 0 : 1, services.Count(x => x.ServiceType == typeof(IHostedService)
            && x.ImplementationType == typeof(OfflinePackGenerationDormantWarningService)));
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
