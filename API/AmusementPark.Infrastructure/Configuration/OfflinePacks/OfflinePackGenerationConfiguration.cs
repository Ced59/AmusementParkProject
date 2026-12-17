using System.Security.Cryptography;
using System.Text.Json;
using System.Text.Json.Serialization;
using Microsoft.Extensions.Configuration;

namespace AmusementPark.Infrastructure.Configuration.OfflinePacks;

/// <summary>Optional local-only generation material. The mounted file is never
/// added to global configuration and cannot override other application settings.</summary>
internal static class OfflinePackGenerationConfiguration
{
    private const int MaximumBytes = 16 * 1024;
    private static readonly JsonSerializerOptions Wire = new()
    {
        UnmappedMemberHandling = JsonUnmappedMemberHandling.Disallow,
        AllowDuplicateProperties = false,
        RespectNullableAnnotations = true,
        MaxDepth = 4
    };

    internal static OfflinePackGenerationSettings Read(IConfiguration configuration,
        string directory = "/run/apf-offline")
    {
        IConfigurationSection section = configuration.GetSection(OfflinePackGenerationSettings.SectionName);
        if (!configuration.GetValue<bool>("OfflinePacks:UseMountedGeneration"))
        {
            return section.Get<OfflinePackGenerationSettings>() ?? new OfflinePackGenerationSettings();
        }
        if (section.Exists())
        {
            throw new InvalidOperationException("Ambiguous offline pack configuration.");
        }
        return ReadFile<OfflinePackGenerationSettings>(directory, "generation.json", settings =>
        {
            if (settings.SigningKeyPath != "" || settings.TrustRegistryPath != "")
            {
                throw new FormatException();
            }
            settings.SigningKeyPath = Path.Combine(directory, "signing.der");
            settings.TrustRegistryPath = Path.Combine(directory, "trust.json");
            if (settings.Enabled && (settings.PrebuildParkId == "" ||
                !IsRegularFile(settings.SigningKeyPath) || !IsRegularFile(settings.TrustRegistryPath)))
            {
                throw new FormatException();
            }
        });
    }

    internal static OfflinePackServingSettings ReadServing(IConfiguration configuration,
        string directory = "/run/apf-offline")
    {
        if (configuration.GetSection(OfflinePackServingSettings.SectionName).Exists())
        {
            throw new InvalidOperationException("Ambiguous offline pack serving configuration.");
        }
        return ReadFile<OfflinePackServingSettings>(directory, "serving.json", _ => { });
    }

    /// <summary>Null when authorities.json is absent: the normal unprovisioned
    /// deployment, pilot authorities disabled. A present file must be strict
    /// and complete, with both key files beside it, even while disabled.</summary>
    internal static PilotAuthoritiesSettings? ReadPilotAuthorities(string directory = "/run/apf-offline")
    {
        if (!File.Exists(Path.Combine(directory, "authorities.json")))
        {
            return null;
        }
        return ReadFile<PilotAuthoritiesSettings>(directory, "authorities.json", settings =>
        {
            settings.Validate();
            if (!IsRegularFile(Path.Combine(directory, "utc-signing.der"))
                || !IsRegularFile(Path.Combine(directory, "withdrawals-signing.der")))
            {
                throw new FormatException();
            }
        });
    }

    private static T ReadFile<T>(string directory, string name, Action<T> validate) where T : class, new()
    {
        byte[] bytes = Array.Empty<byte>();
        try
        {
            string path = Path.Combine(directory, name);
            if (new FileInfo(path).LinkTarget is not null)
            {
                throw new FormatException();
            }
            using FileStream file = File.OpenRead(path);
            if (file.Length is <= 0 or > MaximumBytes)
            {
                throw new FormatException();
            }
            bytes = new byte[(int)file.Length];
            file.ReadExactly(bytes);
            if (file.ReadByte() != -1)
            {
                throw new FormatException();
            }
            T settings = JsonSerializer.Deserialize<T>(bytes, Wire) ?? throw new FormatException();
            validate(settings);
            return settings;
        }
        catch (FileNotFoundException)
        {
            // An empty dedicated volume is the normal, unprovisioned deployment.
            return new T();
        }
        catch (Exception)
        {
            // Configuration parsing errors can contain private material.
            throw new InvalidOperationException("Invalid mounted offline pack configuration.");
        }
        finally
        {
            CryptographicOperations.ZeroMemory(bytes);
        }
    }

    private static bool IsRegularFile(string path)
    {
        FileInfo info = new(path);
        return info.Exists && info.LinkTarget is null && info.Length > 0;
    }
}
