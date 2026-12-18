using AmusementPark.Application.Features.OfflinePacks.Models;
using AmusementPark.Application.Features.OfflinePacks.Ports;
using AmusementPark.Application.Features.OfflinePacks.Services;
using AmusementPark.Infrastructure.Configuration.Images;
using AmusementPark.Infrastructure.Configuration.Mongo;
using AmusementPark.Infrastructure.Configuration.OfflinePacks;
using AmusementPark.Infrastructure.Persistence.Mongo.Repositories;
using AmusementPark.Infrastructure.Services.OfflinePacks;
using Microsoft.Extensions.Configuration;
using Microsoft.Extensions.DependencyInjection;
using Microsoft.Extensions.Logging;
using Minio;
using MongoDB.Driver;

namespace AmusementPark.Infrastructure.DependencyInjection;

/// <summary>Independent read-only client and explicit environment gates. Disabled mode
/// resolves no storage/trust/approval dependency and cannot schedule generation.</summary>
public static class OfflinePackServingServiceCollectionExtensions
{
    public static IServiceCollection AddOfflinePackPilotServing(this IServiceCollection services,
        IConfiguration configuration, bool isolatedStaging, bool production = false,
        bool workerEnabled = true, string mountedDirectory = "/run/apf-offline")
    {
        bool mounted = production && configuration.GetValue<bool>("OfflinePacks:UseMountedGeneration");
        OfflinePackServingSettings serving = mounted
            ? OfflinePackGenerationConfiguration.ReadServing(configuration, mountedDirectory)
            : configuration.GetSection(OfflinePackServingSettings.SectionName)
            .Get<OfflinePackServingSettings>() ?? new OfflinePackServingSettings();
        if (!serving.Enabled)
        {
            services.AddSingleton<IOfflinePackReadService, DisabledOfflinePackReadService>();
            return services;
        }

        OfflinePackGenerationSettings generation = OfflinePackGenerationConfiguration.Read(configuration, mountedDirectory);
        MongoDbSettings mongo = MongoDbSettings.Bind(configuration);
        MinioImageStorageSettings images = configuration.GetSection(MinioImageStorageSettings.SectionName)
            .Get<MinioImageStorageSettings>() ?? new MinioImageStorageSettings();
        serving.Validate(isolatedStaging, generation, mongo, images, mounted);
        if (mounted && !workerEnabled)
        {
            // Deployment candidate instances deliberately run without the durable
            // worker so they never compete with the canonical API. Generation is
            // dormant there (no maintenance fence or cleanup), so pack serving
            // must be dormant too instead of refusing to start: the mounted
            // configuration above is still validated fail-closed, but no device
            // grant is issued and downloads stay unavailable until the canonical
            // worker instance takes over after the deployment switch.
            services.AddSingleton<IOfflinePackReadService, DisabledOfflinePackReadService>();
            services.AddHostedService<OfflinePackServingDormantWarningService>();
            return services;
        }
        if (mounted)
        {
            // The admission timer alone does not provide reader exclusion or object cleanup.
            // Production must stay closed until dedicated maintenance is composed.
            if (!services.Any(x => x.ServiceType == typeof(IOfflinePackMaintenanceFence))
                || !services.Any(x => x.ServiceType == typeof(OfflinePackCleanupService)))
            {
                throw new InvalidOperationException("Private pack maintenance is unavailable.");
            }
            services.AddSingleton(new OfflinePackDeviceGrant(serving.PilotParkIds.Single(), generation.AppVersion,
                serving.AndroidDeviceSpki, serving.DeviceValidFromUtc, serving.DeviceExpiresAtUtc));
        }
        services.AddKeyedSingleton<IMongoClient>("offline-pack-serving-approval",
            (_, _) => new MongoClient(generation.ApprovalMongoUrl));
        services.AddKeyedSingleton<IMinioClient>("offline-pack-serving-read",
            (_, _) => new MinioClient().WithEndpoint(generation.StorageEndpoint)
                .WithCredentials(serving.ReadAccessKey, serving.ReadSecretKey)
                .WithSSL(generation.StorageWithSsl).Build());
        services.AddScoped<IOfflinePackReadService>(provider =>
        {
            IMongoDatabase runtime = provider.GetRequiredService<IMongoDatabase>();
            IMongoDatabase approval = provider.GetRequiredKeyedService<IMongoClient>("offline-pack-serving-approval")
                .GetDatabase(generation.ApprovalDatabaseName);
            IOfflinePackServingGate gate = new MongoOfflinePackServingGate(runtime, approval, mongo,
                serving.PilotParkIds, TimeProvider.System);
            IOfflinePackCurrentPublicationReader publications = new OfflinePackPublicationRepository(runtime);
            IOfflinePackCurrentApprovalReader approvals = new OfflinePackProjectionApprovalReader(approval, runtime,
                TimeProvider.System, generation.AppVersion, generation.ClockTrusted);
            IOfflinePackReadObjectStore objects = new MinioOfflinePackReadObjectStore(
                provider.GetRequiredKeyedService<IMinioClient>("offline-pack-serving-read"),
                generation.StorageBucket, images.Bucket);
            OfflinePackPublishedArtifactReader artifacts = new(objects,
                new PinnedOfflinePackTrustProvider(generation.TrustRegistryPath), TimeProvider.System);
            return new OfflinePackReadService(gate, publications, approvals, artifacts, TimeProvider.System,
                provider.GetRequiredService<ILogger<OfflinePackReadService>>());
        });
        return services;
    }
}
