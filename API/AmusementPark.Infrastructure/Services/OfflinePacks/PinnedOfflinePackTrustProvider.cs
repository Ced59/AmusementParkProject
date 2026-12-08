using System.Text.Json;
using System.Text.Json.Serialization;
using AmusementPark.Application.Features.OfflinePacks.Ports;
using Apf.Mobile.PackContracts;

namespace AmusementPark.Infrastructure.Services.OfflinePacks;

/// <summary>Independent read-only operator-provisioned public key registry.
/// Never derives trust from the signing key or its response. Registry authenticity
/// and monotonic replacement are operational prerequisites (protected mount), not remote key discovery.</summary>
public sealed class PinnedOfflinePackTrustProvider(string registryPath) : IOfflinePackTrustProvider
{
    private static readonly JsonSerializerOptions Wire = new()
    {
        UnmappedMemberHandling = JsonUnmappedMemberHandling.Disallow,
        RespectNullableAnnotations = true, RespectRequiredConstructorParameters = true, MaxDepth = 8
    };

    public async Task<PackTrustSnapshot> GetAsync(CancellationToken cancellationToken)
    {
        byte[] bytes = await OfflinePackProtectedFiles.ReadAsync(registryPath, 16 * 1024, cancellationToken);
        using JsonDocument document = JsonDocument.Parse(bytes, new JsonDocumentOptions { MaxDepth = 8 });
        CheckNames(document.RootElement);
        OfflinePackTrustRegistry registry = document.RootElement.Deserialize<OfflinePackTrustRegistry>(Wire) ?? throw new FormatException("pack_trust");
        if (registry.Keys.Length is < 1 or > 32 || registry.Revoked.Length > 128)
        {
            throw new FormatException("pack_trust_size");
        }
        IEnumerable<PackTrustedKey> keys = registry.Keys.Select(x => new PackTrustedKey(x.Id,
            PackContractReader.DecodeBase64Url(x.SpkiBase64Url, 200), x.NotBeforeUtc, x.NotAfterUtc));
        return new PackTrustSnapshot(keys, registry.Revoked, registry.ValidUntilUtc);
    }

    private static void CheckNames(JsonElement value)
    {
        if (value.ValueKind == JsonValueKind.Array)
        {
            foreach (JsonElement item in value.EnumerateArray())
            {
                CheckNames(item);
            }
        }
        else if (value.ValueKind == JsonValueKind.Object)
        {
            HashSet<string> names = new HashSet<string>(StringComparer.Ordinal);
            foreach (JsonProperty member in value.EnumerateObject())
            {
                if (!names.Add(member.Name))
                {
                    throw new FormatException("pack_trust_duplicate");
                }
                CheckNames(member.Value);
            }
        }
    }

}
