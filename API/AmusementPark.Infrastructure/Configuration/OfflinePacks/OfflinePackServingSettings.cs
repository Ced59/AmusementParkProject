using AmusementPark.Application.Features.OfflinePacks.Models;
using AmusementPark.Infrastructure.Configuration.Images;
using AmusementPark.Infrastructure.Configuration.Mongo;

namespace AmusementPark.Infrastructure.Configuration.OfflinePacks;

/// <summary>Staging and mounted production use distinct, mutually exclusive admission rules.</summary>
public sealed class OfflinePackServingSettings
{
    public const string SectionName = "OfflinePacks:Serving";
    public bool Enabled { get; set; }
    public bool OperationalPrerequisitesVerified { get; set; }
    public bool SourceSnapshotFrozen { get; set; }
    public string[] PilotParkIds { get; set; } = Array.Empty<string>();
    public string ReadAccessKey { get; set; } = "";
    public string ReadSecretKey { get; set; } = "";

    public string AndroidDeviceSpki { get; set; } = "";

    /// <summary>Longest admission window of the single enrolled pilot device (DEC-021).
    /// Aligned on the one-year validity of a pack approval (DEC-019): the operator sets
    /// the window end to the current approval expiry, and the code bound guarantees the
    /// grant can never outlive that horizon by more than the leap-year margin.</summary>
    public static readonly TimeSpan MaximumDeviceWindow = TimeSpan.FromDays(366);

    public DateTimeOffset DeviceValidFromUtc { get; set; }
    public DateTimeOffset DeviceExpiresAtUtc { get; set; }

    internal void Validate(bool isolatedStaging, OfflinePackGenerationSettings generation, MongoDbSettings mongo,
        MinioImageStorageSettings images, bool mountedProduction = false)
    {
        if (!Enabled)
        {
            return;
        }
        if (isolatedStaging == mountedProduction || !OperationalPrerequisitesVerified || !generation.ClockTrusted
            || (isolatedStaging && (!SourceSnapshotFrozen || AndroidDeviceSpki != ""))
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
            || !Path.IsPathFullyQualified(generation.TrustRegistryPath)
            || (mountedProduction && (SourceSnapshotFrozen || !mongo.OfflinePackSourceFenceEnabled
                || !generation.CleanupEnabled || ReadAccessKey == generation.CleanupAccessKey
                || ReadSecretKey == generation.CleanupSecretKey
                || !generation.Enabled || !generation.AdmissionMaintenanceEnabled || !generation.OperationalPrerequisitesVerified
                || PilotParkIds.Length != 1 || PilotParkIds[0] != generation.PrebuildParkId
                || string.Equals(generation.ApprovalDatabaseName, mongo.DatabaseName, StringComparison.OrdinalIgnoreCase)
                || DeviceValidFromUtc == default || DeviceExpiresAtUtc <= DeviceValidFromUtc
                || DeviceExpiresAtUtc - DeviceValidFromUtc > MaximumDeviceWindow || !IsDeviceKey(AndroidDeviceSpki))))
        {
            throw new InvalidOperationException("Offline pack pilot serving prerequisites are not configured.");
        }
    }

    private static bool IsDeviceKey(string value)
    {
        if (value is not { Length: 124 })
        {
            return false;
        }
        try
        {
            byte[] bytes = Convert.FromBase64String(value);
            using System.Security.Cryptography.ECDsa key = System.Security.Cryptography.ECDsa.Create();
            key.ImportSubjectPublicKeyInfo(bytes, out int used);
            return used == bytes.Length && key.ExportParameters(false).Curve.Oid.Value == "1.2.840.10045.3.1.7"
                && Convert.ToBase64String(key.ExportSubjectPublicKeyInfo()) == value;
        }
        catch (Exception) { return false; }
    }
}
