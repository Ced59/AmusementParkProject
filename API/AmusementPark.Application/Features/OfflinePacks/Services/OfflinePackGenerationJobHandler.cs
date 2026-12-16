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
        if (!policy.Enabled)
        {
            return DurableBackgroundJobHandlerResult.DeadLetter("pack_disabled");
        }
        OfflinePackBuildRequest? request;
        try
        {
            if (context.PayloadVersion != PayloadVersion || context.Payload.ValueKind != JsonValueKind.Object
                || context.Payload.GetRawText().Length > 2048
                || context.Payload.EnumerateObject().Select(x => x.Name).Distinct(StringComparer.Ordinal).Count() != 5
                || context.Payload.EnumerateObject().Count() != 5)
            {
                return DurableBackgroundJobHandlerResult.DeadLetter("pack_payload");
            }
            request = context.Payload.Deserialize<OfflinePackBuildRequest>(Wire);
        }
        catch (JsonException)
        {
            return DurableBackgroundJobHandlerResult.DeadLetter("pack_payload");
        }
        if (request is null || !request.IsValid())
        {
            return DurableBackgroundJobHandlerResult.DeadLetter("pack_payload");
        }

        IAsyncDisposable? mutex = await generationLock.TryAcquireAsync(cancellationToken);
        if (mutex is null)
        {
            return DurableBackgroundJobHandlerResult.Retry("pack_generation_busy");
        }
        bool releaseMutex = true;
        try
        {
            return await HandleLockedAsync(request, cancellationToken, () => releaseMutex = false);
        }
        finally
        {
            if (releaseMutex)
            {
                await mutex.DisposeAsync();
            }
        }
    }

    private async Task<DurableBackgroundJobHandlerResult> HandleLockedAsync(
        OfflinePackBuildRequest request, CancellationToken cancellationToken, Action retainMutex)
    {
        // A retry after publication or after slot release must not regenerate.
        // Publication proof is checked under the same mutex as admission and release.
        if (await publications.IsCommittedAsync(request, cancellationToken))
        {
            await ReleaseCommittedAsync(request, cancellationToken);
            return DurableBackgroundJobHandlerResult.Success();
        }
        if (!await admission.IsReservedAsync(request, cancellationToken))
        {
            return DurableBackgroundJobHandlerResult.DeadLetter("pack_not_admitted");
        }

        try
        {
            OfflinePackBuildInput? input = await source.LoadAsync(request, cancellationToken);
            if (input is null)
            {
                return DurableBackgroundJobHandlerResult.DeadLetter("pack_source");
            }
            if (!OfflinePackPublicationTransition.IsApprovalBinding(input.ProjectionSha256, input.ApprovalStamp))
            {
                return DurableBackgroundJobHandlerResult.DeadLetter("pack_approval_binding");
            }
            PackManifestV1 m = input.ManifestTemplate;
            if (m.ParkId != request.ParkId || m.RevisionId != request.RevisionId
                || m.RevisionSequence != request.RevisionSequence || m.Locale != request.Locale || m.Tier != request.Tier)
            {
                return DurableBackgroundJobHandlerResult.DeadLetter("pack_scope");
            }

            OfflinePackArtifact artifact = builder.Build(input, cancellationToken);
            PackEnvelopeV1 envelope = await signer.SignAsync(artifact.ManifestPayload, cancellationToken);
            // Reject a signer response with a different payload even if it is validly signed.
            if (envelope.PayloadBase64Url != PackContractReader.EncodeBase64Url(artifact.ManifestPayload))
            {
                return DurableBackgroundJobHandlerResult.DeadLetter("pack_signature_payload");
            }
            byte[] envelopeBytes = JsonSerializer.SerializeToUtf8Bytes(envelope);
            PackTrustSnapshot trust = await trustProvider.GetAsync(cancellationToken);
            using JsonDocument schema = OfflinePackContractSchemas.Open("manifest-v1.schema.json");
            _ = PackContractReader.Read(envelopeBytes, trust, schema.RootElement, input.ValidationContext);
            cancellationToken.ThrowIfCancellationRequested();

            // No commit until both immutable objects have been uploaded and verified.
            OfflinePackObjectReference catalog = await PutVerifiedAsync(artifact.CatalogChunk, "application/gzip", cancellationToken, retainMutex);
            List<OfflinePackPublishedChunk> additional = new List<OfflinePackPublishedChunk>();
            foreach (OfflinePackChunkArtifact chunk in artifact.AdditionalChunks)
            {
                OfflinePackObjectReference stored = await PutVerifiedAsync(chunk.Bytes, chunk.Descriptor.ContentType, cancellationToken, retainMutex);
                if (!Matches(stored, chunk.Bytes))
                {
                    return DurableBackgroundJobHandlerResult.DeadLetter("pack_storage_integrity");
                }
                additional.Add(new(chunk.Descriptor.Path, stored));
            }
            OfflinePackObjectReference signed = await PutVerifiedAsync(envelopeBytes, "application/json", cancellationToken, retainMutex);
            if (!Matches(catalog, artifact.CatalogChunk) || !Matches(signed, envelopeBytes))
            {
                return DurableBackgroundJobHandlerResult.DeadLetter("pack_storage_integrity");
            }
            PackValidationContext? freshContext = await source.RevalidateAsync(request, input.ApprovalStamp, artifact.Manifest, cancellationToken);
            if (freshContext is null)
            {
                return DurableBackgroundJobHandlerResult.DeadLetter("pack_source_changed");
            }
            // Re-read independent trust after uploads: revocation, key rotation and expiry
            // during generation must not result in committing a now-invalid signature.
            PackTrustSnapshot freshTrust = await trustProvider.GetAsync(cancellationToken);
            _ = PackContractReader.Read(envelopeBytes, freshTrust, schema.RootElement, freshContext);
            cancellationToken.ThrowIfCancellationRequested();
            OfflinePackPublication publication = new OfflinePackPublication(request, catalog, signed, Hash(artifact.ManifestPayload))
            { AdditionalChunks = additional, ProjectionSha256 = input.ProjectionSha256, ApprovalStamp = input.ApprovalStamp };
            if (!await TryCommitAsync(publication, cancellationToken, retainMutex))
            {
                return DurableBackgroundJobHandlerResult.Retry("pack_publication_conflict");
            }
            await ReleaseCommittedAsync(request, cancellationToken);
            return DurableBackgroundJobHandlerResult.Success();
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

    // A dispatched remote mutation whose outcome is unknown may still complete
    // after this handler stops waiting. Retain the writer mutex in that case so
    // orphan cleanup can never run alongside it; operator recovery must first
    // establish quiescence, exactly as for an uncertain cleanup mutation.
    private async Task<OfflinePackObjectReference> PutVerifiedAsync(
        ReadOnlyMemory<byte> bytes, string contentType, CancellationToken cancellationToken, Action retainMutex)
    {
        try
        {
            return await objects.PutVerifiedAsync(bytes, contentType, cancellationToken);
        }
        catch (Exception exception) when (exception is not FormatException)
        {
            // FormatException is a definitive local validation result (quota,
            // metadata or read-back integrity): no mutation is left pending.
            retainMutex();
            throw;
        }
    }

    private async Task<bool> TryCommitAsync(
        OfflinePackPublication publication, CancellationToken cancellationToken, Action retainMutex)
    {
        try
        {
            return await publications.TryCommitAsync(publication, cancellationToken);
        }
        catch (Exception exception) when (exception is not FormatException)
        {
            // FormatException is a definitive local validation result (quota,
            // metadata or read-back integrity): no mutation is left pending.
            retainMutex();
            throw;
        }
    }

    private async Task ReleaseCommittedAsync(OfflinePackBuildRequest request, CancellationToken cancellationToken)
    {
        // A failure here leaves the durable publication authoritative. The worker
        // retries and takes the committed replay path, without signing/uploading again.
        if (!await admission.ReleaseCommittedAsync(request, cancellationToken))
        {
            throw new InvalidOperationException("pack_admission_release_conflict");
        }
    }

    private static bool Matches(OfflinePackObjectReference reference, byte[] bytes) =>
        reference.Length == bytes.LongLength && reference.Sha256 == Hash(bytes)
        && reference.Key == $"v1/sha256/{reference.Sha256[..2]}/{reference.Sha256}";

    private static string Hash(byte[] bytes) => Convert.ToHexString(SHA256.HashData(bytes)).ToLowerInvariant();
}
