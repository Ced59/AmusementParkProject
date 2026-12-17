using AmusementPark.Application.Features.OfflinePacks.Models;
using AmusementPark.Application.Features.OfflinePacks.Ports;
using AmusementPark.Application.Features.OfflinePacks.Services;
using AmusementPark.Application.Features.BackgroundJobs.Ports;
using AmusementPark.Infrastructure.Configuration.OfflinePacks;
using AmusementPark.Infrastructure.Configuration.BackgroundJobs;
using AmusementPark.Infrastructure.Configuration.Images;
using AmusementPark.Infrastructure.Configuration.Mongo;
using AmusementPark.Infrastructure.Persistence.Mongo.Repositories;
using AmusementPark.Infrastructure.Services.OfflinePacks;
using Microsoft.Extensions.Configuration;
using Microsoft.Extensions.DependencyInjection;
using Minio;
using MongoDB.Driver;

namespace AmusementPark.Infrastructure.DependencyInjection;

internal static class OfflinePackServiceCollectionExtensions
{
    internal static IServiceCollection AddOfflinePackGeneration(this IServiceCollection services,
        IConfiguration configuration, MongoDbSettings mongo, MinioImageStorageSettings images,
        DurableBackgroundJobWorkerSettings worker)
    {
        OfflinePackGenerationSettings settings = OfflinePackGenerationConfiguration.Read(configuration);
        if (settings.Enabled && !worker.Enabled)
        {
            // Deployment candidate instances deliberately run without the durable
            // worker so they never compete with the canonical API. Generation is
            // dormant there: no validation against the missing worker, no client,
            // handler or admission maintenance hosted service. The canonical
            // instance keeps generating once the deployment switches over.
            services.AddSingleton(new OfflinePackGenerationPolicy(false));
            services.AddHostedService<OfflinePackGenerationDormantWarningService>();
            return services;
        }
        settings.Validate(mongo.Url, images.Bucket, images.AccessKey, worker.Enabled && worker.HeavyWorkerCount == 1);
        if (settings.CleanupEnabled && (!configuration.GetValue<bool>("OfflinePacks:UseMountedGeneration")
            || !mongo.OfflinePackSourceFenceEnabled || settings.CleanupSecretKey == images.SecretKey
            || string.Equals(settings.ApprovalDatabaseName, mongo.DatabaseName, StringComparison.OrdinalIgnoreCase)))
        {
            throw new InvalidOperationException("Offline pack maintenance requires mounted, isolated configuration.");
        }
        services.AddSingleton(new OfflinePackGenerationPolicy(settings.Enabled));
        if (!settings.Enabled)
        {
            return services;
        } // no client, secrets, handler or background work resolved

        // Separately provisioned read-only approval identity. The runtime Mongo user
        // must not be able to write approvals; deployment must verify ACL independently.
        services.AddKeyedSingleton<IMongoClient>("offline-pack-approval",
            (_, _) => new MongoClient(settings.ApprovalMongoUrl));
        services.AddKeyedSingleton<IMinioClient>("offline-pack-storage",
            (_, _) => new MinioClient().WithEndpoint(settings.StorageEndpoint)
                .WithCredentials(settings.StorageAccessKey, settings.StorageSecretKey)
                .WithSSL(settings.StorageWithSsl).Build());

        services.AddSingleton<OfflinePackBuilder>();
        services.AddScoped<IOfflinePackCatalogReader, OfflinePackCatalogReader>();
        services.AddScoped<OfflinePackProjectionApprovalReader>(provider =>
            new OfflinePackProjectionApprovalReader(
                provider.GetRequiredKeyedService<IMongoClient>("offline-pack-approval")
                    .GetDatabase(settings.ApprovalDatabaseName),
                provider.GetRequiredService<IMongoDatabase>(), TimeProvider.System,
                settings.AppVersion, settings.ClockTrusted));
        services.AddScoped<IOfflinePackProjectionApprovalReader>(provider =>
            provider.GetRequiredService<OfflinePackProjectionApprovalReader>());
        if (settings.PrebuildParkId != "")
        {
            if (string.Equals(settings.ApprovalDatabaseName, mongo.DatabaseName, StringComparison.OrdinalIgnoreCase))
            {
                throw new InvalidOperationException("Offline pack approvals require a separate database.");
            }
            services.AddScoped<IOfflinePackDemandApprovalReader>(provider =>
                provider.GetRequiredService<OfflinePackProjectionApprovalReader>());
            services.AddSingleton(new OfflinePackDemandRequest(settings.PrebuildParkId, "fr", "essential"));
            services.AddScoped<OfflinePackPrebuildService>();
        }
        services.AddScoped<IOfflinePackMediaReader, MinioOfflinePackMediaReader>();
        services.AddScoped<IOfflinePackSource, QualifiedOfflinePackSource>();
        services.AddScoped<IOfflinePackAdmissionLedger>(provider => new OfflinePackAdmissionLedger(
            provider.GetRequiredService<IMongoDatabase>(), mongo));
        services.AddScoped<IOfflinePackPublicationStore, OfflinePackPublicationRepository>();
        services.AddScoped<IOfflinePackGenerationLock, OfflinePackGenerationLock>();
        services.AddScoped<IOfflinePackStorageBudget, OfflinePackStorageBudget>();
        services.AddSingleton<IOfflinePackSigner>(_ => new FileOfflinePackSigner(settings.SigningKeyId, settings.SigningKeyPath));
        services.AddSingleton<IOfflinePackTrustProvider>(_ => new PinnedOfflinePackTrustProvider(settings.TrustRegistryPath));
        services.AddScoped<IOfflinePackObjectStore>(provider => new MinioOfflinePackObjectStore(
            provider.GetRequiredKeyedService<IMinioClient>("offline-pack-storage"), settings.StorageBucket, images.Bucket,
            provider.GetRequiredService<IOfflinePackStorageBudget>()));
        if (settings.CleanupEnabled)
        {
            services.AddKeyedSingleton<IMinioClient>("offline-pack-cleanup",
                (_, _) => new MinioClient().WithEndpoint(settings.StorageEndpoint)
                    .WithCredentials(settings.CleanupAccessKey, settings.CleanupSecretKey)
                    .WithSSL(settings.StorageWithSsl).Build());
            services.AddScoped<IOfflinePackMaintenanceFence>(provider => new OfflinePackMaintenanceFence(
                provider.GetRequiredService<IMongoDatabase>(),
                provider.GetRequiredKeyedService<IMongoClient>("offline-pack-approval").GetDatabase(settings.ApprovalDatabaseName),
                provider.GetRequiredKeyedService<IMinioClient>("offline-pack-cleanup"),
                settings.StorageEndpoint, settings.StorageBucket, images.Bucket, settings.CleanupAccessKey));
            services.AddScoped<IOfflinePackCleanupInventory, OfflinePackCleanupInventory>();
            services.AddScoped<IOfflinePackCleanupObjectStore>(provider => new MinioOfflinePackCleanupObjectStore(
                provider.GetRequiredKeyedService<IMinioClient>("offline-pack-cleanup"), settings.StorageBucket, images.Bucket));
            services.AddScoped<OfflinePackCleanupService>();
        }
        services.AddScoped<OfflinePackAdmissionService>();
        if (settings.AdmissionMaintenanceEnabled)
        {
            services.AddHostedService<OfflinePackAdmissionMaintenanceBackgroundService>();
        }
        services.AddScoped<IDurableBackgroundJobHandler, OfflinePackGenerationJobHandler>();
        return services;
    }
}
