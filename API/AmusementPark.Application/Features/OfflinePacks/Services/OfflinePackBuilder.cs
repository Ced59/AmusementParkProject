using System.IO.Compression;
using System.Security.Cryptography;
using System.Text.Json;
using AmusementPark.Application.Features.OfflinePacks.Models;
using AmusementPark.Core.Domain.Parks;
using Apf.Mobile.PackContracts;

namespace AmusementPark.Application.Features.OfflinePacks.Services;

/// <summary>Bounded public catalogue and already-published media generator. No map tiles, private fields,
/// user data, signing keys, storage or network. A qualified projection is mandatory for real jobs.</summary>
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
            || template.Tier is not ("essential" or "complete"))
        {
            throw new FormatException("source_eligibility");
        }

        // Explicit allowlist, never serialize the domain object or its admin/private fields.
        byte[] raw = JsonSerializer.SerializeToUtf8Bytes(new { parkId = park.Id, isVisible = true, name = park.Name });
        if (raw.Length > MaximumCatalogBytes)
        {
            throw new FormatException("catalog_size");
        }
        using JsonDocument catalog = JsonDocument.Parse(raw);
        using JsonDocument catalogSchema = OfflinePackContractSchemas.Open("catalog-record-v1.schema.json");
        PackPublicCatalogGate.Validate(catalog.RootElement, catalogSchema.RootElement, template.ParkId,
            template.Locale, input.ResolvedLocale, park.IsPubliclyDiscoverable(), input.OfflineRightConfirmed);
        if (!template.Rights.Any(r => r.Id == input.CatalogRightId && r.Offline))
        {
            throw new FormatException("source_right");
        }
        OfflinePackChunkArtifact catalogChunk = Compress("catalog", raw, input.CatalogRightId, cancellationToken);
        List<OfflinePackChunkArtifact> additional = new List<OfflinePackChunkArtifact>();
        if (input.Projection is not null)
        {
            if (!ReferenceEquals(input.Projection.Park, park) ||
                !template.Rights.Any(r => r.Id == input.CatalogRightId && r.Offline && r.Transformation))
            {
                throw new FormatException("projection_right");
            }
            IReadOnlyDictionary<string, byte[]> roles = OfflinePackProjectionCodec.Encode(input.Projection);
            if (!roles["catalog"].AsSpan().SequenceEqual(raw))
            {
                throw new FormatException("projection_catalog");
            }
            foreach (string role in new[] { "items", "points", "zones" })
            {
                additional.Add(Compress(role, roles[role], input.CatalogRightId, cancellationToken));
            }
        }
        OfflinePackMediaPolicy.Validate(input.Media);
        if (input.Projection is not null)
        {
            OfflinePackMediaPolicy.ValidateOwners(input.Projection, input.Media);
        }
        if (template.Tier == "essential" && input.Media.Count != 0 ||
            template.Tier == "complete" && (input.Projection is null || input.Media.Count == 0
                || string.CompareOrdinal(template.PublishedAtUtc, "2026-12-08T00:00:00Z") < 0))
        {
            throw new FormatException("pack_media_tier");
        }
        foreach (OfflinePackMediaAsset media in input.Media.OrderBy(x => x.Path, StringComparer.Ordinal))
        {
            cancellationToken.ThrowIfCancellationRequested();
            byte[] bytes = media.Bytes.ToArray();
            string hash = Convert.ToHexString(SHA256.HashData(bytes)).ToLowerInvariant();
            PackManifestV1ChunksItem chunk = new PackManifestV1ChunksItem
            {
                Id = OfflinePackMediaPolicy.Identity(media), Role = media.Role,
                Format = media.ContentType == "image/jpeg" ? "jpeg" : OfflinePackMediaPolicy.Extension(media.ContentType),
                Path = media.Path, TransferBytes = bytes.Length, ExpandedBytes = bytes.Length,
                Sha256 = hash, ContentType = media.ContentType, RightId = OfflinePackMediaPolicy.Identity(media),
                Etag = "\"" + hash + "\""
            };
            using MemoryStream verify = new MemoryStream(bytes, writable: false);
            PackChunkIntegrity.VerifyTransfer(verify, chunk);
            additional.Add(new(chunk, bytes));
        }
        bool hasPlan = input.Media.Any(x => x.Role == "plan");
        PackManifestV1ChunksItem[] chunks = new[] { catalogChunk }.Concat(additional).Select(x => x.Descriptor).ToArray();
        long transfer = chunks.Sum(x => x.TransferBytes);
        long expanded = chunks.Sum(x => x.ExpandedBytes);
        PackManifestV1 manifest = template with
        {
            Chunks = chunks,
            Sources = template.Sources.Concat(input.Media.Select(OfflinePackMediaPolicy.Source)).ToArray(),
            Rights = template.Rights.Concat(input.Media.Select(x => OfflinePackMediaPolicy.Right(x, template))).ToArray(),
            Readiness = new PackManifestV1Readiness
            {
                Catalog = true, Map = false, Plan = hasPlan, Hours = false,
                Pricing = false, Restrictions = false, Live = false, Routing = false
            },
            ValidityByDataType = new PackManifestV1ValidityByDataType
            {
                Catalog = template.ExpiresAtUtc, Map = null, Plan = hasPlan ? template.ExpiresAtUtc : null, Hours = null,
                Pricing = null, Restrictions = null
            },
            TotalTransferBytes = transfer, TotalExpandedBytes = expanded,
            RequiredFreeBytes = transfer + expanded
        };
        using JsonDocument schema = OfflinePackContractSchemas.Open("manifest-v1.schema.json");
        byte[] payload = PackManifestWriter.Write(manifest, schema.RootElement, input.ValidationContext);
        return new OfflinePackArtifact(manifest, payload, catalogChunk.Bytes) { AdditionalChunks = additional };
    }

    private static OfflinePackChunkArtifact Compress(string role, byte[] raw, string rightId, CancellationToken cancellationToken)
    {
        cancellationToken.ThrowIfCancellationRequested();
        if (raw.Length is <= 0 or > OfflinePackProjectionCodec.MaximumRoleBytes)
        {
            throw new FormatException("chunk_size");
        }
        using MemoryStream destination = new MemoryStream();
        using (GZipStream gzip = new GZipStream(destination, CompressionLevel.Fastest, leaveOpen: true))
        {
            gzip.Write(raw);
        }
        cancellationToken.ThrowIfCancellationRequested();
        byte[] compressed = destination.ToArray();
        if (compressed.Length > 256 * 1024)
        {
            throw new FormatException("chunk_transfer_limit");
        }
        string hash = Convert.ToHexString(SHA256.HashData(compressed)).ToLowerInvariant();
        PackManifestV1ChunksItem chunk = new PackManifestV1ChunksItem
        {
            Id = role, Role = role, Format = "json-gzip", Path = role + ".json.gz",
            TransferBytes = compressed.Length, ExpandedBytes = raw.Length, Sha256 = hash,
            ContentType = "application/gzip", RightId = rightId, Etag = "\"" + hash + "\""
        };
        using MemoryStream verify = new MemoryStream(compressed, writable: false);
        PackChunkIntegrity.VerifyTransfer(verify, chunk);
        verify.Position = 0;
        PackChunkIntegrity.VerifyGzipExpansion(verify, chunk);
        return new OfflinePackChunkArtifact(chunk, compressed);
    }
}
