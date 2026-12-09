using System.Security.Cryptography;
using System.Text.Json;
using AmusementPark.Application.Features.OfflinePacks.Models;
using AmusementPark.Application.Features.OfflinePacks.Ports;
using Apf.Mobile.PackContracts;

namespace AmusementPark.Application.Features.OfflinePacks.Services;

/// <summary>Verifies the actual signed representation and its complete reference inventory.
/// No generation, catalogue reprojection, URL construction or positive authorization cache.
/// This service must run inside the serving fence; it does not establish visibility or freshness
/// of the source approval by itself.</summary>
public sealed class OfflinePackPublishedArtifactReader(
    IOfflinePackReadObjectStore objects, IOfflinePackTrustProvider trust, TimeProvider clock)
{
    public async Task<OfflinePackVerifiedArtifact?> ReadManifestAsync(OfflinePackPublication publication,
        OfflinePackProjectionApproval approval, string platform, string appVersion,
        IReadOnlySet<string> capabilities, CancellationToken cancellationToken)
    {
        cancellationToken.ThrowIfCancellationRequested();
        OfflinePackBuildRequest request = publication.Request;
        PackValidationContext context = approval.ValidationContext;
        if (!OfflinePackPublicationTransition.IsValid(publication)
            || !OfflinePackPublicationTransition.HasApprovalBinding(publication)
            || approval.ProjectionSha256 != publication.ProjectionSha256
            || QualifiedOfflinePackSource.ComputeApprovalStamp(approval) != publication.ApprovalStamp
            || context.ParkId != request.ParkId || context.Locale != request.Locale || context.Tier != request.Tier
            || context.LastAcceptedSequence != request.RevisionSequence - 1
            || platform is not ("android" or "ios") || appVersion is null || appVersion.Length > 20
            || capabilities.Count > 8)
        {
            return null;
        }
        try
        {
            byte[]? envelope = await ReadExactAsync(publication.Envelope, "application/json", cancellationToken);
            if (envelope is null)
            {
                return null;
            }
            PackTrustSnapshot snapshot = await trust.GetAsync(cancellationToken);
            using JsonDocument schema = OfflinePackContractSchemas.Open("manifest-v1.schema.json");
            PackValidationContext fresh = context with
            { Platform = platform, AppVersion = appVersion, Capabilities = capabilities, NowUtc = clock.GetUtcNow() };
            PackManifestV1 manifest = PackContractReader.Read(envelope, snapshot, schema.RootElement, fresh);
            using JsonDocument parsedEnvelope = JsonDocument.Parse(envelope);
            byte[] payload = PackContractReader.DecodeBase64Url(
                parsedEnvelope.RootElement.GetProperty("payloadBase64Url").GetString()!, 240000);
            if (Hash(payload) != publication.PayloadSha256
                || manifest.RevisionId != request.RevisionId || manifest.RevisionSequence != request.RevisionSequence
                || !MatchesApprovedTemplate(manifest, approval.ManifestTemplate)
                || !MatchesInventory(publication, manifest, approval.RightId))
            {
                return null;
            }
            DateTimeOffset trustExpiry = snapshot.ValidUntilFor(parsedEnvelope.RootElement.GetProperty("keyId").GetString()!, fresh);
            DateTimeOffset manifestExpiry = DateTimeOffset.Parse(manifest.ExpiresAtUtc, System.Globalization.CultureInfo.InvariantCulture);
            DateTimeOffset deadline = new[] { trustExpiry, manifestExpiry }.Min();
            foreach (string? value in new[] { manifest.ValidityByDataType.Catalog, manifest.ValidityByDataType.Map,
                manifest.ValidityByDataType.Plan, manifest.ValidityByDataType.Hours, manifest.ValidityByDataType.Pricing,
                manifest.ValidityByDataType.Restrictions })
            {
                if (value is not null)
                {
                    DateTimeOffset expiry = DateTimeOffset.Parse(value, System.Globalization.CultureInfo.InvariantCulture);
                    if (expiry < deadline)
                    {
                        deadline = expiry;
                    }
                }
            }
            return new OfflinePackVerifiedArtifact(publication, manifest, envelope, deadline);
        }
        catch (Exception exception) when (exception is FormatException or JsonException or CryptographicException
            or InvalidOperationException or OverflowException or System.Text.DecoderFallbackException)
        {
            return null;
        }
    }

    /// <summary>For manifest/readiness, verify every referenced object one at a time.
    /// No complete pack buffer is retained. A chunk request also verifies its selected bytes.</summary>
    public async Task<bool> VerifyAllChunksAsync(OfflinePackVerifiedArtifact artifact, CancellationToken cancellationToken)
    {
        foreach (PackManifestV1ChunksItem descriptor in artifact.Manifest.Chunks)
        {
            if (await ReadChunkAsync(artifact, descriptor.Id, cancellationToken) is null)
            {
                return false;
            }
        }
        return true;
    }

    public async Task<byte[]?> ReadChunkAsync(OfflinePackVerifiedArtifact artifact, string chunkId,
        CancellationToken cancellationToken)
    {
        cancellationToken.ThrowIfCancellationRequested();
        if (chunkId is null || chunkId.Length > 96)
        {
            return null;
        }
        PackManifestV1ChunksItem? descriptor = artifact.Manifest.Chunks.SingleOrDefault(x => x.Id == chunkId);
        if (descriptor is null)
        {
            return null;
        }
        OfflinePackObjectReference? reference = Reference(artifact.Publication, descriptor);
        if (reference is null || !Matches(reference, descriptor))
        {
            return null;
        }
        return await ReadExactAsync(reference, descriptor.ContentType, cancellationToken);
    }

    private async Task<byte[]?> ReadExactAsync(OfflinePackObjectReference reference, string contentType,
        CancellationToken cancellationToken)
    {
        if (!OfflinePackStorageLimits.IsValid(reference.Sha256, reference.Length)
            || reference.Key != $"v1/sha256/{reference.Sha256[..2]}/{reference.Sha256}")
        {
            return null;
        }
        byte[]? bytes = await objects.ReadVerifiedAsync(reference, contentType, cancellationToken);
        return bytes is not null && bytes.LongLength == reference.Length && Hash(bytes) == reference.Sha256
            ? bytes : null;
    }

    private static bool MatchesApprovedTemplate(PackManifestV1 manifest, PackManifestV1 template)
    {
        // Only the fields that the existing generator calculates may differ from the
        // independently approved template. Its identity, dates, compatibility, fallbacks
        // and original rights/sources are immutable.
        int media = manifest.Chunks.Count(x => x.Role is "image" or "plan");
        if (manifest.Rights.Count != template.Rights.Count + media || manifest.Sources.Count != template.Sources.Count + media
            || !manifest.Rights.Take(template.Rights.Count).SequenceEqual(template.Rights)
            || !manifest.Sources.Take(template.Sources.Count).SequenceEqual(template.Sources))
        {
            return false;
        }
        PackManifestV1 normalized = manifest with
        {
            Chunks = template.Chunks, Sources = template.Sources, Rights = template.Rights,
            Readiness = template.Readiness, ValidityByDataType = template.ValidityByDataType,
            TotalTransferBytes = template.TotalTransferBytes, TotalExpandedBytes = template.TotalExpandedBytes,
            RequiredFreeBytes = template.RequiredFreeBytes
        };
        return JsonSerializer.SerializeToUtf8Bytes(normalized).AsSpan()
            .SequenceEqual(JsonSerializer.SerializeToUtf8Bytes(template));
    }

    private static bool MatchesInventory(OfflinePackPublication publication, PackManifestV1 manifest, string catalogRight)
    {
        if (manifest.Chunks.Count != 1 + publication.AdditionalChunks.Count
            || manifest.Chunks.Count < 4 || manifest.Chunks.Count > 4 + OfflinePackMediaPolicy.MaximumAssets
            || manifest.Readiness.Map || manifest.Readiness.Hours || manifest.Readiness.Pricing
            || manifest.Readiness.Restrictions || manifest.Readiness.Live || manifest.Readiness.Routing)
        {
            return false;
        }
        string[] required = ["catalog", "items", "points", "zones"];
        if (required.Any(role => manifest.Chunks.Count(x => x.Role == role) != 1))
        {
            return false;
        }
        foreach (PackManifestV1ChunksItem descriptor in manifest.Chunks)
        {
            OfflinePackObjectReference? reference = Reference(publication, descriptor);
            if (reference is null || !Matches(reference, descriptor))
            {
                return false;
            }
            if (required.Contains(descriptor.Role, StringComparer.Ordinal))
            {
                if (descriptor.Id != descriptor.Role || descriptor.Path != descriptor.Role + ".json.gz"
                    || descriptor.Format != "json-gzip" || descriptor.RightId != catalogRight
                    || descriptor.ExpandedBytes is <= 0 or > OfflinePackProjectionCodec.MaximumRoleBytes)
                {
                    return false;
                }
            }
            else if (descriptor.Role is "image" or "plan")
            {
                if (!OfflinePackMediaPolicy.IsPath(descriptor.Path)
                    || descriptor.Role != (descriptor.Path.StartsWith("plans/", StringComparison.Ordinal) ? "plan" : "image")
                    || descriptor.ExpandedBytes != descriptor.TransferBytes
                    || descriptor.RightId != descriptor.Id)
                {
                    return false;
                }
                string id = "media-" + Hash(System.Text.Encoding.UTF8.GetBytes(descriptor.Path));
                PackManifestV1RightsItem right = manifest.Rights.Single(x => x.Id == descriptor.RightId);
                PackManifestV1SourcesItem source = manifest.Sources.Single(x => x.Id == right.SourceId);
                if (descriptor.Id != id || right.SourceId != id || right.LicenseId != "apf-editorial-attestation"
                    || right.ProofRef != OfflinePackMediaPolicy.ProofRef || !right.Offline || right.Transformation
                    || source.Publisher != "Amusement Parks Fun"
                    || right.VerifiedAtUtc != manifest.PublishedAtUtc || right.ExpiresAtUtc != manifest.ExpiresAtUtc)
                {
                    return false;
                }
            }
            else
            {
                return false;
            }
        }
        int images = manifest.Chunks.Count(x => x.Role == "image");
        int plans = manifest.Chunks.Count(x => x.Role == "plan");
        return images <= OfflinePackMediaPolicy.MaximumImages && plans <= OfflinePackMediaPolicy.MaximumPlans
            && (publication.Request.Tier == "complete" ? images + plans > 0 : images + plans == 0);
    }

    private static OfflinePackObjectReference? Reference(OfflinePackPublication publication, PackManifestV1ChunksItem descriptor) =>
        descriptor.Role == "catalog" ? publication.Catalog :
            publication.AdditionalChunks.SingleOrDefault(x => x.Path == descriptor.Path)?.Object;

    private static bool Matches(OfflinePackObjectReference reference, PackManifestV1ChunksItem descriptor) =>
        reference.Length == descriptor.TransferBytes && reference.Sha256 == descriptor.Sha256
        && OfflinePackStorageLimits.IsValid(reference.Sha256, reference.Length)
        && reference.Key == $"v1/sha256/{reference.Sha256[..2]}/{reference.Sha256}";

    private static string Hash(ReadOnlySpan<byte> bytes) =>
        Convert.ToHexString(SHA256.HashData(bytes)).ToLowerInvariant();
}
