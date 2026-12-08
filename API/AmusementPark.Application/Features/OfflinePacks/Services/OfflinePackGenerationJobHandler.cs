using System.Security.Cryptography;
using System.Text.Json;
using System.Text.Json.Serialization;
using AmusementPark.Application.Features.BackgroundJobs.Models;
using AmusementPark.Application.Features.BackgroundJobs.Ports;
using AmusementPark.Application.Features.OfflinePacks.Models;
using AmusementPark.Application.Features.OfflinePacks.Ports;
using Apf.Mobile.PackContracts;

namespace AmusementPark.Application.Features.OfflinePacks.Services;

/// <summary>Uses the existing durable worker. Intentionally not registered/enabled until
/// source qualification, admission quotas, publication persistence and storage are ready.
/// </summary>
public sealed class OfflinePackGenerationJobHandler(
    OfflinePackGenerationPolicy policy,
    IOfflinePackSource source,
    OfflinePackBuilder builder,
    IOfflinePackSigner signer,
    IOfflinePackTrustProvider trustProvider,
    IOfflinePackObjectStore objects,
    IOfflinePackPublicationStore publications,
    IOfflinePackAdmissionLedger admission,
    IOfflinePackGenerationLock generationLock) : IDurableBackgroundJobHandler
{
    public const string Kind = "mobile.offline-pack.generate";
    public const int PayloadVersion = 1;
    private static readonly JsonSerializerOptions Wire = new()
    {
        UnmappedMemberHandling = JsonUnmappedMemberHandling.Disallow,
        RespectRequiredConstructorParameters = true,
        MaxDepth = 8
    };

    public DurableBackgroundJobHandlerDefinition Definition { get; } = new(
        Kind, DurableBackgroundJobWorkload.Heavy, new[] { PayloadVersion },
        TimeSpan.FromMinutes(2), 3, TimeSpan.FromSeconds(30), TimeSpan.FromMinutes(5), maximumConcurrency: 1);

    public async Task<DurableBackgroundJobHandlerResult> HandleAsync(
        DurableBackgroundJobExecutionContext context, CancellationToken cancellationToken)
    {
        cancellationToken.ThrowIfCancellationRequested();
        if (!policy.Enabled) return DurableBackgroundJobHandlerResult.DeadLetter("pack_disabled");
        OfflinePackBuildRequest? request;
        try
        {
            if (context.PayloadVersion != PayloadVersion || context.Payload.ValueKind != JsonValueKind.Object
                || context.Payload.GetRawText().Length > 2048
                || context.Payload.EnumerateObject().Select(x => x.Name).Distinct(StringComparer.Ordinal).Count() != 5
                || context.Payload.EnumerateObject().Count() != 5)
                return DurableBackgroundJobHandlerResult.DeadLetter("pack_payload");
            request = context.Payload.Deserialize<OfflinePackBuildRequest>(Wire);
        }
        catch (JsonException)
        {
            return DurableBackgroundJobHandlerResult.DeadLetter("pack_payload");
        }
        if (request is null || !request.IsValid())
            return DurableBackgroundJobHandlerResult.DeadLetter("pack_payload");

        if (!await admission.IsReservedAsync(request, cancellationToken))
            return DurableBackgroundJobHandlerResult.DeadLetter("pack_not_admitted");

        await using var mutex = await generationLock.TryAcquireAsync(cancellationToken);
        if (mutex is null) return DurableBackgroundJobHandlerResult.Retry("pack_generation_busy");

        // A retry after successful publication need not regenerate or sign again.
        if (await publications.IsCommittedAsync(request, cancellationToken))
            return DurableBackgroundJobHandlerResult.Success();

        try
        {
            var input = await source.LoadAsync(request, cancellationToken);
            if (input is null) return DurableBackgroundJobHandlerResult.DeadLetter("pack_source");
            var m = input.ManifestTemplate;
            if (m.ParkId != request.ParkId || m.RevisionId != request.RevisionId
                || m.RevisionSequence != request.RevisionSequence || m.Locale != request.Locale || m.Tier != request.Tier)
                return DurableBackgroundJobHandlerResult.DeadLetter("pack_scope");

            var artifact = builder.Build(input, cancellationToken);
            var envelope = await signer.SignAsync(artifact.ManifestPayload, cancellationToken);
            // Reject a signer response with a different payload even if it is validly signed.
            if (envelope.PayloadBase64Url != PackContractReader.EncodeBase64Url(artifact.ManifestPayload))
                return DurableBackgroundJobHandlerResult.DeadLetter("pack_signature_payload");
            byte[] envelopeBytes = JsonSerializer.SerializeToUtf8Bytes(envelope);
            var trust = await trustProvider.GetAsync(cancellationToken);
            using var schema = OfflinePackContractSchemas.Open("manifest-v1.schema.json");
            _ = PackContractReader.Read(envelopeBytes, trust, schema.RootElement, input.ValidationContext);
            cancellationToken.ThrowIfCancellationRequested();

            // No commit until both immutable objects have been uploaded and verified.
            var catalog = await objects.PutVerifiedAsync(artifact.CatalogChunk, "application/gzip", cancellationToken);
            var additional = new List<OfflinePackPublishedChunk>();
            foreach (var chunk in artifact.AdditionalChunks)
            {
                var stored = await objects.PutVerifiedAsync(chunk.Bytes, chunk.Descriptor.ContentType, cancellationToken);
                if (!Matches(stored, chunk.Bytes))
                    return DurableBackgroundJobHandlerResult.DeadLetter("pack_storage_integrity");
                additional.Add(new(chunk.Descriptor.Path, stored));
            }
            var signed = await objects.PutVerifiedAsync(envelopeBytes, "application/json", cancellationToken);
            if (!Matches(catalog, artifact.CatalogChunk) || !Matches(signed, envelopeBytes))
                return DurableBackgroundJobHandlerResult.DeadLetter("pack_storage_integrity");
            var freshContext = await source.RevalidateAsync(request, input.ApprovalStamp, artifact.Manifest, cancellationToken);
            if (freshContext is null)
                return DurableBackgroundJobHandlerResult.DeadLetter("pack_source_changed");
            // Re-read independent trust after uploads: revocation, key rotation and expiry
            // during generation must not result in committing a now-invalid signature.
            var freshTrust = await trustProvider.GetAsync(cancellationToken);
            _ = PackContractReader.Read(envelopeBytes, freshTrust, schema.RootElement, freshContext);
            cancellationToken.ThrowIfCancellationRequested();
            var publication = new OfflinePackPublication(request, catalog, signed, Hash(artifact.ManifestPayload))
            { AdditionalChunks = additional };
            return await publications.TryCommitAsync(publication, cancellationToken)
                ? DurableBackgroundJobHandlerResult.Success()
                : DurableBackgroundJobHandlerResult.Retry("pack_publication_conflict");
        }
        catch (FormatException)
        {
            return DurableBackgroundJobHandlerResult.DeadLetter("pack_invalid");
        }
        catch (CryptographicException)
        {
            return DurableBackgroundJobHandlerResult.DeadLetter("pack_signature");
        }
        // Transport/persistence failures and cancellation propagate to the durable worker;
        // it owns lease, bounded retries and cancellation handling.
    }

    private static bool Matches(OfflinePackObjectReference reference, byte[] bytes) =>
        reference.Length == bytes.LongLength && reference.Sha256 == Hash(bytes)
        && reference.Key == $"v1/sha256/{reference.Sha256[..2]}/{reference.Sha256}";

    private static string Hash(byte[] bytes) => Convert.ToHexString(SHA256.HashData(bytes)).ToLowerInvariant();
}
