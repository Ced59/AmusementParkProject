using System;
using System.Linq;
using System.Text.Json;

namespace Apf.Mobile.PackContracts;

/// <summary>Deterministic v1 payload bytes, independent of input enumeration order for sets.
/// Fallback locale order remains meaningful. ECDSA signatures need not be byte-deterministic.
/// No keys, publishing, data projection or network.</summary>
public static class PackManifestWriter
{
    public static byte[] Write(PackManifestV1 manifest, JsonElement schema, PackValidationContext context)
    {
        var ordered = manifest with
        {
            Sources = manifest.Sources.OrderBy(x => x.Id, StringComparer.Ordinal).ToArray(),
            Rights = manifest.Rights.OrderBy(x => x.Id, StringComparer.Ordinal).ToArray(),
            Chunks = manifest.Chunks.OrderBy(x => x.Id, StringComparer.Ordinal).ToArray(),
            Compatibility = manifest.Compatibility with
            {
                RequiredCapabilities = manifest.Compatibility.RequiredCapabilities.OrderBy(x => x, StringComparer.Ordinal).ToArray()
            }
        };
        var bytes = JsonSerializer.SerializeToUtf8Bytes(ordered);
        PackContractReader.Require(bytes.Length <= PackContractReader.MaxPayloadBytes, "size");
        using var document = JsonDocument.Parse(bytes);
        PackSchemaValidator.Validate(document.RootElement, schema);
        PackManifestValidator.ValidateNewRevision(ordered, context);
        return bytes;
    }
}
