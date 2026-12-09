using AmusementPark.Application.Features.OfflinePacks.Models;
using AmusementPark.Application.Features.OfflinePacks.Ports;
using AmusementPark.Core.OfflinePacks.Readiness;
using Apf.Mobile.PackContracts;
using Microsoft.Extensions.Logging;

namespace AmusementPark.Application.Features.OfflinePacks.Services;

/// <summary>Read-only orchestration of the exact current publication. No job or writer port,
/// positive cache, fallback to previous or catalogue reprojection. The exclusive pilot
/// fence is held across evidence collection and actual response disposal.</summary>
public sealed class OfflinePackReadService(IOfflinePackServingGate gate, IOfflinePackCurrentPublicationReader publications,
    IOfflinePackCurrentApprovalReader approvals, OfflinePackPublishedArtifactReader artifacts,
    TimeProvider clock, ILogger<OfflinePackReadService> logger) : IOfflinePackReadService
{
    public IReadOnlyList<string> PilotParkIds => gate.PilotParkIds;

    public async Task<OfflinePackReadSession> OpenAsync(OfflinePackReadRequest request, string? revisionId, string? chunkId,
        CancellationToken cancellationToken)
    {
        cancellationToken.ThrowIfCancellationRequested();
        if (!request.IsValid() || !PilotParkIds.Contains(request.ParkId, StringComparer.Ordinal)
            || revisionId is { Length: > 96 or 0 } || chunkId is { Length: > 96 or 0 }
            || chunkId is not null && revisionId is null)
        {
            return OfflinePackReadSession.Denied(OfflinePackReadDecision.Hidden);
        }
        IAsyncDisposable? fence = null;
        OfflinePackReadDecision denied = OfflinePackReadDecision.Hidden;
        try
        {
            fence = await gate.TryEnterAsync(cancellationToken);
            if (fence is null || !await gate.IsVisibleAsync(request.ParkId, cancellationToken))
            {
                return OfflinePackReadSession.Denied(denied);
            }
            denied = OfflinePackReadDecision.OnlineOnly;
            OfflinePackPublication? publication = await publications.ReadCurrentAsync(request.ParkId, request.Locale,
                request.Tier, cancellationToken);
            if (publication is null || revisionId is not null && publication.Request.RevisionId != revisionId)
            {
                return OfflinePackReadSession.Denied(denied);
            }

            OfflinePackServingPermit? permit = await gate.ReadPermitAsync(publication, cancellationToken);
            OfflinePackProjectionApproval? approval = await approvals.ReadForCurrentAsync(publication, cancellationToken);
            if (permit is null || permit.SourceEpoch <= 0 || permit.ExpiresAtUtc <= clock.GetUtcNow() || approval is null)
            {
                return OfflinePackReadSession.Denied(denied);
            }
            OfflinePackVerifiedArtifact? verified = await artifacts.ReadManifestAsync(publication, approval, request.Platform,
                request.AppVersion, request.Capabilities, cancellationToken);
            if (verified is null)
            {
                return OfflinePackReadSession.Denied(denied);
            }

            byte[]? representation = null;
            string? type = null;
            string? sha = null;
            if (chunkId is null)
            {
                if (!await artifacts.VerifyAllChunksAsync(verified, cancellationToken))
                {
                    return OfflinePackReadSession.Denied(denied);
                }
                if (revisionId is not null)
                {
                    representation = verified.EnvelopeBytes;
                    type = "application/json";
                    sha = publication.Envelope.Sha256;
                }
            }
            else
            {
                PackManifestV1ChunksItem? descriptor = verified.Manifest.Chunks.SingleOrDefault(x => x.Id == chunkId);
                if (descriptor is null)
                {
                    return OfflinePackReadSession.Denied(denied);
                }
                representation = await artifacts.ReadChunkAsync(verified, chunkId, cancellationToken);
                if (representation is null)
                {
                    return OfflinePackReadSession.Denied(denied);
                }
                type = descriptor.ContentType;
                sha = descriptor.Sha256;
            }

            // Do not let a successful object read override current visibility or a
            // withdrawal. The independent approval and exact pointer are re-read.
            denied = OfflinePackReadDecision.Hidden;
            if (!await gate.IsVisibleAsync(request.ParkId, cancellationToken))
            {
                return OfflinePackReadSession.Denied(denied);
            }
            denied = OfflinePackReadDecision.OnlineOnly;
            OfflinePackPublication? current = await publications.ReadCurrentAsync(request.ParkId, request.Locale,
                request.Tier, cancellationToken);
            OfflinePackServingPermit? freshPermit = await gate.ReadPermitAsync(publication, cancellationToken);
            OfflinePackProjectionApproval? freshApproval = await approvals.ReadForCurrentAsync(publication, cancellationToken);
            if (current is null || !SamePublication(publication, current) || freshPermit != permit || freshApproval is null)
            {
                return OfflinePackReadSession.Denied(denied);
            }
            OfflinePackVerifiedArtifact? fresh = await artifacts.ReadManifestAsync(current, freshApproval, request.Platform,
                request.AppVersion, request.Capabilities, cancellationToken);
            if (fresh is null)
            {
                return OfflinePackReadSession.Denied(denied);
            }
            // The final trust verification performs I/O. Confirm again after it so an
            // epoch close or approval withdrawal during that I/O cannot be returned.
            denied = OfflinePackReadDecision.Hidden;
            if (!await gate.IsVisibleAsync(request.ParkId, cancellationToken))
            {
                return OfflinePackReadSession.Denied(denied);
            }
            denied = OfflinePackReadDecision.OnlineOnly;
            if (await gate.ReadPermitAsync(publication, cancellationToken) != permit
                || await approvals.ReadForCurrentAsync(publication, cancellationToken) is null)
            {
                return OfflinePackReadSession.Denied(denied);
            }
            DateTimeOffset now = clock.GetUtcNow();
            DateTimeOffset deadline = new[] { permit.ExpiresAtUtc, fresh.EvidenceExpiresAtUtc, now.AddSeconds(10) }.Min();
            OfflinePackReadIdentity identity = new(publication.Request.ParkId, publication.Request.Locale,
                publication.Request.Tier, publication.Request.RevisionId, publication.Request.RevisionSequence,
                publication.Envelope.Sha256, publication.ProjectionSha256!);
            OfflinePackReadEvidence evidence = new(identity, identity, true, true, freshApproval.ValidationContext.ClockTrusted,
                true, true, true, true, deadline);
            if (OfflinePackReadPolicy.Evaluate(identity, evidence, now) != OfflinePackReadDecision.Available)
            {
                return OfflinePackReadSession.Denied(denied);
            }
            cancellationToken.ThrowIfCancellationRequested();
            OfflinePackReadSession session = OfflinePackReadSession.Available(fresh, representation, type, sha, deadline, fence);
            fence = null; // ownership transferred; held through the response
            return session;
        }
        catch (OperationCanceledException)
        {
            throw;
        }
        catch (Exception exception)
        {
            // Do not include private keys, URLs, object paths, Mongo documents or exception messages.
            logger.LogWarning("Offline read failed closed ({FailureType})", exception.GetType().Name);
            return OfflinePackReadSession.Denied(OfflinePackReadDecision.Hidden);
        }
        finally
        {
            if (fence is not null)
            {
                await fence.DisposeAsync();
            }
        }
    }

    private static bool SamePublication(OfflinePackPublication left, OfflinePackPublication right) =>
        left.Request == right.Request && left.Catalog == right.Catalog && left.Envelope == right.Envelope
        && left.PayloadSha256 == right.PayloadSha256 && left.ProjectionSha256 == right.ProjectionSha256
        && left.ApprovalStamp == right.ApprovalStamp
        && left.AdditionalChunks.OrderBy(x => x.Path, StringComparer.Ordinal)
            .SequenceEqual(right.AdditionalChunks.OrderBy(x => x.Path, StringComparer.Ordinal));
}
