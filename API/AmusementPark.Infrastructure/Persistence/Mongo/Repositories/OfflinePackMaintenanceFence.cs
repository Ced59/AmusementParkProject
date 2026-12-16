using AmusementPark.Application.Features.OfflinePacks.Ports;
using Minio;
using Minio.DataModel;
using Minio.DataModel.Args;
using MongoDB.Bson;
using MongoDB.Driver;

namespace AmusementPark.Infrastructure.Persistence.Mongo.Repositories;

/// <summary>All readers take the same durable lock before the global writer mutex.
/// Operators must hold both locks for changes to bucket access, versioning and the
/// external isolation approval. No TTL, signed URLs or other object writers.</summary>
internal sealed class OfflinePackMaintenanceFence : IOfflinePackMaintenanceFence
{
    private readonly IOfflinePackGenerationLock readers;
    private readonly IMongoCollection<BsonDocument> permissions;
    private readonly IMinioClient client;
    private readonly string bucket;
    private readonly string endpoint;
    private readonly string runtimeName;
    private readonly string maintenanceIdentity;

    internal OfflinePackMaintenanceFence(IMongoDatabase runtime, IMongoDatabase approval,
        IMinioClient client, string endpoint, string bucket, string imageBucket, string maintenanceIdentity)
    {
        runtimeName = runtime.DatabaseNamespace.DatabaseName;
        if (string.Equals(runtimeName, approval.DatabaseNamespace.DatabaseName, StringComparison.OrdinalIgnoreCase)
            || string.IsNullOrWhiteSpace(endpoint) || string.IsNullOrWhiteSpace(maintenanceIdentity)
            || string.IsNullOrWhiteSpace(bucket) || string.IsNullOrWhiteSpace(imageBucket)
            || string.Equals(bucket, imageBucket, StringComparison.OrdinalIgnoreCase))
        {
            throw new InvalidOperationException("Maintenance requires isolated storage and approvals.");
        }
        readers = OfflinePackGenerationLock.Readers(runtime);
        permissions = approval.GetCollection<BsonDocument>("offlinePackMaintenancePermits")
            .WithReadPreference(ReadPreference.Primary).WithReadConcern(ReadConcern.Majority);
        this.client = client;
        this.bucket = bucket;
        this.endpoint = endpoint;
        this.maintenanceIdentity = maintenanceIdentity;
    }

    public async Task<IAsyncDisposable?> TryEnterAsync(CancellationToken cancellationToken)
    {
        IAsyncDisposable? reader = await readers.TryAcquireAsync(cancellationToken);
        if (reader is null)
        {
            return null;
        }
        bool admitted = false;
        try
        {
            BsonDocument? permission = await permissions.Find(Builders<BsonDocument>.Filter.Eq("_id", "cleanup-v1"))
                .FirstOrDefaultAsync(cancellationToken);
            if (permission is null || !Matches(permission))
            {
                return null;
            }
            VersioningConfiguration? versioning = await client.GetVersioningAsync(
                new GetVersioningArgs().WithBucket(bucket), cancellationToken);
            cancellationToken.ThrowIfCancellationRequested();
            admitted = versioning?.Status == "Off";
            return admitted ? reader : null;
        }
        finally
        {
            if (!admitted)
            {
                await reader.DisposeAsync();
            }
        }
    }

    private bool Matches(BsonDocument document)
    {
        bool Exact(string name, string expected) => document.TryGetValue(name, out BsonValue value)
            && value.IsString && value.AsString == expected;
        bool Confirmed(string name) => document.TryGetValue(name, out BsonValue value)
            && value.IsBoolean && value.AsBoolean;

        return document.ElementCount == 8
            && Exact("_id", "cleanup-v1") && Exact("runtime", runtimeName)
            && Exact("endpoint", endpoint) && Exact("bucket", bucket)
            && Exact("identity", maintenanceIdentity) && Confirmed("exclusiveAccess")
            && Confirmed("noSignedUrls") && Confirmed("cleanupApproved");
    }
}
