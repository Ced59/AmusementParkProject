using System.Security.Cryptography;
using Microsoft.Extensions.Configuration;

namespace AmusementPark.Infrastructure.Tests.Services.OfflinePacks;

/// <summary>Mounted offline pack directory fixture: generation.json, serving.json and
/// the key files the mounted reader requires, in a throwaway temporary directory.</summary>
public sealed class MountedOfflinePackFixture : IDisposable
{
    private readonly DirectoryInfo directory = Directory.CreateTempSubdirectory("apf-mounted-");

    public MountedOfflinePackFixture(bool cleanupEnabled = true)
    {
        using ECDsa key = ECDsa.Create(ECCurve.NamedCurves.nistP256);
        string spki = Convert.ToBase64String(key.ExportSubjectPublicKeyInfo());
        DateTimeOffset start = DateTimeOffset.UtcNow;
        string generation = $$"""
            {"Enabled":true,"CleanupEnabled":{{(cleanupEnabled ? "true" : "false")}},
            "CleanupAccessKey":"cleanup","CleanupSecretKey":"cleanup-secret",
            "AdmissionMaintenanceEnabled":true,"PrebuildParkId":"fixture",
            "OperationalPrerequisitesVerified":true,"ClockTrusted":true,"AppVersion":"0.2.4",
            "ApprovalMongoUrl":"approval-url","ApprovalDatabaseName":"approval",
            "StorageEndpoint":"storage","StorageAccessKey":"write","StorageSecretKey":"write-secret",
            "StorageBucket":"packs"}
            """;
        string serving = $$"""
            {"Enabled":true,"OperationalPrerequisitesVerified":true,"PilotParkIds":["fixture"],
            "ReadAccessKey":"read","ReadSecretKey":"read-secret","AndroidDeviceSpki":"{{spki}}",
            "DeviceValidFromUtc":"{{start:O}}","DeviceExpiresAtUtc":"{{start.AddHours(1):O}}"}
            """;
        File.WriteAllText(Path.Combine(this.Directory, "generation.json"), generation);
        File.WriteAllText(Path.Combine(this.Directory, "serving.json"), serving);
        File.WriteAllText(Path.Combine(this.Directory, "signing.der"), "fixture");
        File.WriteAllText(Path.Combine(this.Directory, "trust.json"), "{}");
        this.Configuration = new ConfigurationBuilder().AddInMemoryCollection(
            new Dictionary<string, string?>
            {
                ["OfflinePacks:UseMountedGeneration"] = "true",
                ["MongoDB:OfflinePackSourceFenceEnabled"] = "true",
                ["MongoDB:DatabaseName"] = "runtime",
                ["MongoDB:Url"] = "runtime-url"
            }).Build();
    }

    public string Directory => this.directory.FullName;

    public IConfigurationRoot Configuration { get; }

    public void Dispose()
    {
        this.directory.Delete(recursive: true);
    }
}
