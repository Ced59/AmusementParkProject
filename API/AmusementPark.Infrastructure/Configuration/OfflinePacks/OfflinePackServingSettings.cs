using AmusementPark.Application.Features.OfflinePacks.Models;
using AmusementPark.Infrastructure.Configuration.Images;
using AmusementPark.Infrastructure.Configuration.Mongo;

namespace AmusementPark.Infrastructure.Configuration.OfflinePacks;

/// <summary>First serving implementation is restricted to an explicitly isolated staging
/// environment with an externally verified frozen source. Production remains disabled
/// until every editorial/background writer participates in the epoch interlock.</summary>
public sealed class OfflinePackServingSettings
{
    public const string SectionName = "OfflinePacks:Serving";
    public bool Enabled { get; set; }
    public bool OperationalPrerequisitesVerified { get; set; }
    public bool SourceSnapshotFrozen { get; set; }
    public string[] PilotParkIds { get; set; } = Array.Empty<string>();
    public string ReadAccessKey { get; set; } = "";
    public string ReadSecretKey { get; set; } = "";

    internal void Validate(bool isolatedStaging, OfflinePackGenerationSettings generation, MongoDbSettings mongo,
        MinioImageStorageSettings images)
    {
        if (!Enabled)
        {
            return;
        }
        if (!isolatedStaging || !OperationalPrerequisitesVerified || !SourceSnapshotFrozen || !generation.ClockTrusted
            || PilotParkIds is null || PilotParkIds.Length is < 1 or > 4
            || PilotParkIds.Distinct(StringComparer.Ordinal).Count() != PilotParkIds.Length
            || PilotParkIds.Any(id => !OfflinePackBuildRequest.IsValidScope(id, "fr", "essential"))
            || !new OfflinePackReadRequest(PilotParkIds[0], "fr", "essential", "android", generation.AppVersion,
                new HashSet<string> { "catalog" }).IsValid()
            || string.IsNullOrWhiteSpace(generation.ApprovalMongoUrl) || generation.ApprovalMongoUrl == mongo.Url
            || string.IsNullOrWhiteSpace(generation.ApprovalDatabaseName) || generation.ApprovalDatabaseName == mongo.DatabaseName
            || string.IsNullOrWhiteSpace(generation.StorageEndpoint) || string.IsNullOrWhiteSpace(generation.StorageBucket)
            || string.Equals(generation.StorageBucket, images.Bucket, StringComparison.OrdinalIgnoreCase)
            || string.IsNullOrWhiteSpace(ReadAccessKey) || string.IsNullOrWhiteSpace(ReadSecretKey)
            || ReadAccessKey == generation.StorageAccessKey || ReadAccessKey == images.AccessKey
            || ReadSecretKey == generation.StorageSecretKey || ReadSecretKey == images.SecretKey
            || !Path.IsPathFullyQualified(generation.TrustRegistryPath))
        {
            throw new InvalidOperationException("Offline pack pilot serving prerequisites are not configured.");
        }
    }
}
