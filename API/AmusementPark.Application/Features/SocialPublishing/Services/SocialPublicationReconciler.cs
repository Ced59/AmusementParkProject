using AmusementPark.Application.Errors;
using AmusementPark.Application.Features.SocialPublishing.Contracts;
using AmusementPark.Application.Features.SocialPublishing.Ports;
using AmusementPark.Core.Domain.SocialPublishing;
using Microsoft.Extensions.Logging;

namespace AmusementPark.Application.Features.SocialPublishing.Services;

public sealed class SocialPublicationReconciler
{
    private readonly ISocialPublicationRepository repository;
    private readonly ILogger<SocialPublicationReconciler> logger;

    public SocialPublicationReconciler(
        ISocialPublicationRepository repository,
        ILogger<SocialPublicationReconciler> logger)
    {
        this.repository = repository;
        this.logger = logger;
    }

    public async Task<ApplicationResult<SocialPublicationRecovery>> RecoverFailedAsync(
        ISocialPublisher publisher,
        SocialPublication publication,
        string? requestedByUserId,
        CancellationToken cancellationToken)
    {
        SocialPublisherLinkReconciliationResult reconciliation = await this.TryReconcileAsync(
            publisher,
            publication,
            cancellationToken);
        if (!reconciliation.IsSuccess)
        {
            return ApplicationResult<SocialPublicationRecovery>.Failure(
                SocialPublishingApplicationErrors.PublisherOperationFailed(reconciliation.FailureMessage));
        }

        if (reconciliation.IsAmbiguous)
        {
            return ApplicationResult<SocialPublicationRecovery>.Failure(
                SocialPublishingApplicationErrors.PublicationReconciliationAmbiguous());
        }

        if (!reconciliation.IsFound)
        {
            return ApplicationResult<SocialPublicationRecovery>.Success(
                new SocialPublicationRecovery(false, null));
        }

        publication.RequestedByUserId = requestedByUserId;
        if (publication.Format == SocialPublicationFormat.PhotoWithLinkComment)
        {
            return await this.RecoverPhotoPublicationAsync(
                publisher,
                publication,
                reconciliation,
                cancellationToken);
        }

        SocialPublication recovered = await this.MarkAsPublishedAsync(
            publication,
            reconciliation,
            null,
            cancellationToken);
        return ApplicationResult<SocialPublicationRecovery>.Success(
            new SocialPublicationRecovery(true, recovered));
    }

    public async Task<SocialPublication?> RecoverLostResponseAsync(
        ISocialPublisher publisher,
        SocialPublication publication,
        Exception exception,
        CancellationToken cancellationToken)
    {
        this.logger.LogWarning(
            exception,
            "Social publication {PublicationId} lost the publisher response; attempting reconciliation.",
            publication.Id);
        if (publication.Trigger != SocialPublicationTrigger.AutomaticParkPublication)
        {
            return null;
        }

        SocialPublisherLinkReconciliationResult reconciliation = await this.TryReconcileAsync(
            publisher,
            publication,
            cancellationToken);
        if (!reconciliation.IsSuccess || !reconciliation.IsFound || reconciliation.IsAmbiguous)
        {
            return null;
        }

        if (publication.Format == SocialPublicationFormat.PhotoWithLinkComment)
        {
            ApplicationResult<SocialPublicationRecovery> recovery = await this.RecoverPhotoPublicationAsync(
                publisher,
                publication,
                reconciliation,
                cancellationToken);
            if (!recovery.IsSuccess)
            {
                return null;
            }

            // Publication récupérée complète, ou post retrouvé avec le
            // commentaire manquant déjà persisté par la récupération.
            return recovery.Value?.Publication ?? publication;
        }

        return await this.MarkAsPublishedAsync(publication, reconciliation, null, cancellationToken);
    }

    private async Task<ApplicationResult<SocialPublicationRecovery>> RecoverPhotoPublicationAsync(
        ISocialPublisher publisher,
        SocialPublication publication,
        SocialPublisherLinkReconciliationResult reconciliation,
        CancellationToken cancellationToken)
    {
        // Le post photo retrouvé ne suffit pas : la publication n'est
        // complète que si le commentaire porteur du lien est présent.
        string commentMessage = SocialPublicationMessageBuilder.BuildLinkCommentMessage(
            new Uri(publication.Url, UriKind.Absolute));
        SocialPublisherCommentLookupResult lookup;
        try
        {
            lookup = await publisher.FindLinkCommentAsync(
                reconciliation.ExternalPostId!,
                commentMessage,
                cancellationToken);
        }
        catch (OperationCanceledException) when (cancellationToken.IsCancellationRequested)
        {
            throw;
        }
        catch (Exception exception)
        {
            this.logger.LogWarning(
                exception,
                "Social publication {PublicationId} link comment could not be checked.",
                publication.Id);
            return ApplicationResult<SocialPublicationRecovery>.Failure(
                SocialPublishingApplicationErrors.PublisherOperationFailed(null));
        }

        if (!lookup.IsSuccess)
        {
            return ApplicationResult<SocialPublicationRecovery>.Failure(
                SocialPublishingApplicationErrors.PublisherOperationFailed(lookup.FailureMessage));
        }

        if (!lookup.IsFound)
        {
            // Post présent, commentaire absent : conserver l'échec explicite
            // et laisser la reprise ne refaire que le commentaire manquant.
            await this.MarkCommentMissingAsync(publication, reconciliation, cancellationToken);
            return ApplicationResult<SocialPublicationRecovery>.Success(
                new SocialPublicationRecovery(false, null));
        }

        SocialPublication recovered = await this.MarkAsPublishedAsync(
            publication,
            reconciliation,
            lookup.ExternalCommentId,
            cancellationToken);
        return ApplicationResult<SocialPublicationRecovery>.Success(
            new SocialPublicationRecovery(true, recovered));
    }

    private async Task<SocialPublication> MarkCommentMissingAsync(
        SocialPublication publication,
        SocialPublisherLinkReconciliationResult reconciliation,
        CancellationToken cancellationToken)
    {
        publication.Status = SocialPublicationStatus.Failed;
        publication.PublishedAtUtc = null;
        publication.ExternalPostId = reconciliation.ExternalPostId;
        publication.ExternalPostUrl = reconciliation.ExternalPostUrl;
        publication.CommentStatus = SocialPublicationCommentStatus.Missing;
        publication.FailureCode = SocialPublicationService.LinkCommentMissingFailureCode;
        publication.FailureMessage = "Le post photo existe, mais le commentaire porteur du lien est absent.";
        publication.Touch();
        return await this.repository.UpdateAsync(publication, cancellationToken);
    }

    private async Task<SocialPublisherLinkReconciliationResult> TryReconcileAsync(
        ISocialPublisher publisher,
        SocialPublication publication,
        CancellationToken cancellationToken)
    {
        try
        {
            return await publisher.ReconcilePublishedLinkAsync(
                new SocialPublisherLinkReconciliationRequest(
                    publication.Message,
                    publication.AttemptedAtUtc ?? publication.RequestedAtUtc),
                cancellationToken);
        }
        catch (OperationCanceledException) when (cancellationToken.IsCancellationRequested)
        {
            throw;
        }
        catch (Exception exception)
        {
            this.logger.LogWarning(
                exception,
                "Social publication {PublicationId} could not be reconciled with the publisher.",
                publication.Id);
            return new SocialPublisherLinkReconciliationResult(
                false,
                false,
                false,
                null,
                null,
                "publisher-reconciliation-unavailable",
                "Facebook n'a pas pu confirmer si la publication existe déjà.");
        }
    }

    private async Task<SocialPublication> MarkAsPublishedAsync(
        SocialPublication publication,
        SocialPublisherLinkReconciliationResult reconciliation,
        string? externalCommentId,
        CancellationToken cancellationToken)
    {
        publication.Status = SocialPublicationStatus.Published;
        publication.PublishedAtUtc = publication.AttemptedAtUtc ?? DateTime.UtcNow;
        publication.LastSynchronizedAtUtc = DateTime.UtcNow;
        publication.ExternalPostId = reconciliation.ExternalPostId;
        publication.ExternalPostUrl = reconciliation.ExternalPostUrl;
        publication.FailureCode = null;
        publication.FailureMessage = null;
        if (publication.Format == SocialPublicationFormat.PhotoWithLinkComment)
        {
            publication.ExternalCommentId = externalCommentId;
            publication.CommentStatus = SocialPublicationCommentStatus.Published;
        }

        publication.Touch();
        return await this.repository.UpdateAsync(publication, cancellationToken);
    }
}
