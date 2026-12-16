using AmusementPark.Application.Features.OfflinePacks.Models;
using System.Text.RegularExpressions;

namespace AmusementPark.Infrastructure.Configuration.OfflinePacks;

/// <summary>Disabled by default. All provisioning is external; this feature never creates buckets,
/// accounts, approvals or signing keys. No settings values are logged.</summary>
public sealed class OfflinePackGenerationSettings
{
    public const string SectionName = "OfflinePacks:Generation";
    public bool Enabled { get; set; }
    public bool CleanupEnabled { get; set; }
    public string CleanupAccessKey { get; set; } = "";
    public string CleanupSecretKey { get; set; } = "";
    public bool AdmissionMaintenanceEnabled { get; set; }
    // One explicit server-side scope. Empty means no automatic build.
    public string PrebuildParkId { get; set; } = "";
    public bool OperationalPrerequisitesVerified { get; set; }
    public bool ClockTrusted { get; set; }
    public string AppVersion { get; set; } = "";
    public string ApprovalMongoUrl { get; set; } = "";
    public string ApprovalDatabaseName { get; set; } = "";
    public string StorageEndpoint { get; set; } = "";
    public string StorageAccessKey { get; set; } = "";
    public string StorageSecretKey { get; set; } = "";
    public bool StorageWithSsl { get; set; } = true;
    public string StorageBucket { get; set; } = "";
    public string SigningKeyId { get; set; } = "";
    public string SigningKeyPath { get; set; } = "";
    public string TrustRegistryPath { get; set; } = "";

    internal void Validate(string runtimeMongoUrl, string imageBucket, string imageAccessKey, bool heavyWorkerEnabled)
    {
        if (PrebuildParkId != "" && (!Enabled || !AdmissionMaintenanceEnabled ||
            !OfflinePackBuildRequest.IsValidScope(PrebuildParkId, "fr", "essential")))
        {
            throw new InvalidOperationException("Offline pack prebuild requires a single valid park and admission maintenance.");
        }
        if (CleanupEnabled && (PrebuildParkId == "" || string.IsNullOrWhiteSpace(CleanupAccessKey)
            || string.IsNullOrWhiteSpace(CleanupSecretKey) || CleanupAccessKey == imageAccessKey
            || CleanupAccessKey == StorageAccessKey || CleanupSecretKey == StorageSecretKey))
        {
            throw new InvalidOperationException("Offline pack cleanup requires dedicated credentials and prebuild.");
        }
        if (!Enabled)
        {
            if (AdmissionMaintenanceEnabled)
            {
                throw new InvalidOperationException("Offline pack admission maintenance requires generation.");
            }
            return;
        }
        // An explicit operational gate is necessary but does not establish ACL or NTP evidence itself.
        if (!OperationalPrerequisitesVerified || !ClockTrusted || !heavyWorkerEnabled
            || !Regex.IsMatch(AppVersion, @"\A(0|[1-9][0-9]{0,5})\.(0|[1-9][0-9]{0,5})\.(0|[1-9][0-9]{0,5})\z")
            || string.IsNullOrWhiteSpace(ApprovalMongoUrl) || ApprovalMongoUrl == runtimeMongoUrl
            || string.IsNullOrWhiteSpace(ApprovalDatabaseName)
            || string.IsNullOrWhiteSpace(StorageEndpoint) || string.IsNullOrWhiteSpace(StorageAccessKey)
            || string.IsNullOrWhiteSpace(StorageSecretKey) || StorageAccessKey == imageAccessKey
            || string.IsNullOrWhiteSpace(StorageBucket) || string.Equals(StorageBucket, imageBucket, StringComparison.OrdinalIgnoreCase)
            || !Regex.IsMatch(SigningKeyId, @"\A[A-Za-z0-9][A-Za-z0-9_-]{0,95}\z")
            || !Path.IsPathFullyQualified(SigningKeyPath) || !Path.IsPathFullyQualified(TrustRegistryPath)
            || string.Equals(Path.GetFullPath(SigningKeyPath), Path.GetFullPath(TrustRegistryPath), StringComparison.OrdinalIgnoreCase))
        {
            throw new InvalidOperationException("Offline pack generation prerequisites are not configured.");
        }
    }
}
