using System.IO.Compression;
using System.Security.Cryptography;
using System.Text.Json;
using AmusementPark.Application.Features.OfflinePacks.Models;
using AmusementPark.Core.Domain.Parks;
using Apf.Mobile.PackContracts;

namespace AmusementPark.Application.Features.OfflinePacks.Services;

/// <summary>First bounded generator: a minimal public catalogue chunk only.
/// No media, maps, private fields, user data, signing keys, storage or network.
/// The full revision projection must be implemented before enabling generation.</summary>
public sealed class OfflinePackBuilder
{
    public const int MaximumCatalogBytes = 4096;

    public OfflinePackArtifact Build(OfflinePackBuildInput input, CancellationToken cancellationToken)
    {
        ArgumentNullException.ThrowIfNull(input);
        cancellationToken.ThrowIfCancellationRequested();
        Park park = input.Park;
        PackManifestV1 template = input.ManifestTemplate;
        if (!park.IsPubliclyDiscoverable() || !park.Status.IsOpenToVisitors()
            || !input.OfflineRightConfirmed || input.ResolvedLocale != template.Locale
            || park.Id != template.ParkId || park.Name is null || park.Name.Length > 1000
            || template.Tier != "essential")
            throw new FormatException("source_eligibility");

        // Explicit allowlist, never serialize the domain object or its admin/private fields.
        byte[] raw = JsonSerializer.SerializeToUtf8Bytes(new { parkId = park.Id, isVisible = true, name = park.Name });
        if (raw.Length > MaximumCatalogBytes) throw new FormatException("catalog_size");
        using var catalog = JsonDocument.Parse(raw);
        using var catalogSchema = OfflinePackContractSchemas.Open("catalog-record-v1.schema.json");
        PackPublicCatalogGate.Validate(catalog.RootElement, catalogSchema.RootElement, template.ParkId,
            template.Locale, input.ResolvedLocale, park.IsPubliclyDiscoverable(), input.OfflineRightConfirmed);
        if (!template.Rights.Any(r => r.Id == input.CatalogRightId && r.Offline))
            throw new FormatException("source_right");
        using var destination = new MemoryStream();
        using (var gzip = new GZipStream(destination, CompressionLevel.Fastest, leaveOpen: true))
            gzip.Write(raw);
        cancellationToken.ThrowIfCancellationRequested();
        byte[] compressed = destination.ToArray();
        string hash = Convert.ToHexString(SHA256.HashData(compressed)).ToLowerInvariant();
        var chunk = new PackManifestV1ChunksItem
        {
            Id = "catalog", Role = "catalog", Format = "json-gzip", Path = "catalog.json.gz",
            TransferBytes = compressed.Length, ExpandedBytes = raw.Length, Sha256 = hash,
            ContentType = "application/gzip", RightId = input.CatalogRightId, Etag = "\"" + hash + "\""
        };
        // Build readiness from what actually exists, never from a caller's optimistic claims.
        var manifest = template with
        {
            Chunks = new[] { chunk },
            Readiness = new PackManifestV1Readiness
            {
                Catalog = true, Map = false, Plan = false, Hours = false,
                Pricing = false, Restrictions = false, Live = false, Routing = false
            },
            ValidityByDataType = new PackManifestV1ValidityByDataType
            {
                Catalog = template.ExpiresAtUtc, Map = null, Plan = null, Hours = null,
                Pricing = null, Restrictions = null
            },
            TotalTransferBytes = compressed.Length, TotalExpandedBytes = raw.Length,
            RequiredFreeBytes = compressed.Length + raw.Length
        };
        using var schema = OfflinePackContractSchemas.Open("manifest-v1.schema.json");
        byte[] payload = PackManifestWriter.Write(manifest, schema.RootElement, input.ValidationContext);
        using var verify = new MemoryStream(compressed, writable: false);
        PackChunkIntegrity.VerifyTransfer(verify, chunk);
        verify.Position = 0;
        PackChunkIntegrity.VerifyGzipExpansion(verify, chunk);
        return new OfflinePackArtifact(manifest, payload, compressed);
    }
}
