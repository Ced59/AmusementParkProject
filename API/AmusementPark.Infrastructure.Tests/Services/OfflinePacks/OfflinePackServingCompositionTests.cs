using System.Security.Cryptography;
using AmusementPark.Infrastructure.Configuration.Images;
using AmusementPark.Infrastructure.Configuration.Mongo;
using AmusementPark.Infrastructure.Configuration.OfflinePacks;
using AmusementPark.Application.Features.OfflinePacks.Ports;
using AmusementPark.Application.Features.OfflinePacks.Services;
using AmusementPark.Application.Features.OfflinePacks.Models;
using AmusementPark.Infrastructure.DependencyInjection;
using AmusementPark.Infrastructure.Services.OfflinePacks;
using Microsoft.Extensions.Hosting;
using Microsoft.Extensions.Configuration;
using Microsoft.Extensions.DependencyInjection;
using Xunit;

namespace AmusementPark.Infrastructure.Tests.Services.OfflinePacks;

public sealed class OfflinePackServingCompositionTests
{
    [Fact]
    public void ProductionRequiresOneFencedPrebuildAndBoundedP256Grant()
    {
        using ECDsa key = ECDsa.Create(ECCurve.NamedCurves.nistP256);
        DateTimeOffset start = DateTimeOffset.UtcNow;
        MongoDbSettings mongo = new() { OfflinePackSourceFenceEnabled = true, DatabaseName = "runtime" };
        MinioImageStorageSettings images = new();
        OfflinePackGenerationSettings generation = new()
        {
            Enabled = true, CleanupEnabled = true, AdmissionMaintenanceEnabled = true, OperationalPrerequisitesVerified = true,
            ClockTrusted = true, AppVersion = "0.2.4", ApprovalDatabaseName = "approval", ApprovalMongoUrl = "approval-url",
            PrebuildParkId = "fixture", StorageEndpoint = "storage", StorageBucket = "packs",
            TrustRegistryPath = Path.GetFullPath("trust.json")
        };
        OfflinePackServingSettings serving = new()
        {
            Enabled = true, OperationalPrerequisitesVerified = true, PilotParkIds = ["fixture"],
            ReadAccessKey = "read", ReadSecretKey = "test", DeviceValidFromUtc = start,
            DeviceExpiresAtUtc = start.AddDays(1), AndroidDeviceSpki = Convert.ToBase64String(key.ExportSubjectPublicKeyInfo())
        };
        void Validate() => serving.Validate(false, generation, mongo, images, mountedProduction: true);
        Validate();
        Assert.Throws<InvalidOperationException>(() => serving.Validate(false, generation, mongo, images));
        Assert.Throws<InvalidOperationException>(() => serving.Validate(true, generation, mongo, images, true));
        generation.CleanupEnabled = false;
        Assert.Throws<InvalidOperationException>(Validate);
        generation.CleanupEnabled = true;
        mongo.OfflinePackSourceFenceEnabled = false;
        Assert.Throws<InvalidOperationException>(Validate);
        mongo.OfflinePackSourceFenceEnabled = true;
        serving.PilotParkIds = ["another"];
        Assert.Throws<InvalidOperationException>(Validate);
        serving.PilotParkIds = ["fixture"];
        serving.DeviceExpiresAtUtc = start.AddDays(366);
        Validate();
        serving.DeviceExpiresAtUtc = start.AddDays(367);
        Assert.Throws<InvalidOperationException>(Validate);
        serving.DeviceExpiresAtUtc = start.AddHours(1);
        serving.AndroidDeviceSpki = new string('A', 124);
        Assert.Throws<InvalidOperationException>(Validate);
    }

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

    [Fact]
    public void MountedServingIsDormantOnWorkerlessDeploymentCandidate()
    {
        using MountedOfflinePackFixture fixture = new();
        ServiceCollection services = new();
        services.AddOfflinePackPilotServing(fixture.Configuration, isolatedStaging: false,
            production: true, workerEnabled: false, mountedDirectory: fixture.MountedDirectory);
        Assert.Contains(services, descriptor =>
            descriptor.ServiceType == typeof(IOfflinePackReadService)
            && descriptor.ImplementationType == typeof(DisabledOfflinePackReadService));
        Assert.Contains(services, descriptor =>
            descriptor.ServiceType == typeof(IHostedService)
            && descriptor.ImplementationType == typeof(OfflinePackServingDormantWarningService));
        Assert.DoesNotContain(services, descriptor =>
            descriptor.ServiceType == typeof(OfflinePackDeviceGrant));
    }

    [Fact]
    public void MountedServingWithWorkerStillRequiresMaintenance()
    {
        using MountedOfflinePackFixture fixture = new();
        ServiceCollection services = new();
        InvalidOperationException exception = Assert.Throws<InvalidOperationException>(() =>
            services.AddOfflinePackPilotServing(fixture.Configuration, isolatedStaging: false,
                production: true, workerEnabled: true, mountedDirectory: fixture.MountedDirectory));
        Assert.Equal("Private pack maintenance is unavailable.", exception.Message);
    }

    [Fact]
    public void MountedServingValidationStillFailsClosedOnWorkerlessCandidate()
    {
        using MountedOfflinePackFixture fixture = new(cleanupEnabled: false);
        ServiceCollection services = new();
        Assert.Throws<InvalidOperationException>(() =>
            services.AddOfflinePackPilotServing(fixture.Configuration, isolatedStaging: false,
                production: true, workerEnabled: false, mountedDirectory: fixture.MountedDirectory));
        Assert.Empty(services);
    }
}
