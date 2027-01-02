using AmusementPark.Application.Common.Results;
using AmusementPark.Application.Errors;
using AmusementPark.Application.Features.Images.Contracts;
using AmusementPark.Application.Features.Images.Ports;
using AmusementPark.Application.Features.Seo.Models;
using AmusementPark.Application.Features.Seo.Ports;
using AmusementPark.Application.Features.SocialPublishing.Contracts;
using AmusementPark.Application.Features.SocialPublishing.Ports;
using AmusementPark.Application.Features.SocialPublishing.Services;
using AmusementPark.Application.Ports;
using AmusementPark.Core.Domain.Images;
using AmusementPark.Core.Domain.Parks;
using AmusementPark.Core.Domain.SocialPublishing;
using Microsoft.Extensions.Logging.Abstractions;
using Moq;
using Xunit;

namespace AmusementPark.Application.Tests.Features.SocialPublishing.Services;

public sealed class SocialPublicationServiceTests
{
    [Fact]
    public async Task PublishManualAsync_WhenRequestIsValid_ShouldPublishAndPersistResult()
    {
        InMemorySocialPublicationRepository repository = new InMemorySocialPublicationRepository();
        StubSocialPublisher publisher = StubSocialPublisher.Configured();
        SocialPublicationService service = CreateService(repository, publisher);

        ApplicationResult<SocialPublication> result = await service.PublishManualAsync(
            new SocialLinkPublicationRequest(
                SocialNetwork.Facebook,
                " Découvrez ce parc ! ",
                "https://amusement-parks.fun/fr/park/park-1/test#gallery",
                Format: SocialPublicationFormat.Link),
            "admin-1",
            CancellationToken.None);

        Assert.True(result.IsSuccess);
        Assert.NotNull(result.Value);
        Assert.Equal(SocialPublicationStatus.Published, result.Value.Status);
        Assert.Equal("Découvrez ce parc !", result.Value.Message);
        Assert.Equal("https://amusement-parks.fun/fr/park/park-1/test", result.Value.Url);
        Assert.Equal("facebook-post-1", result.Value.ExternalPostId);
        Assert.Equal("admin-1", result.Value.CreatedByUserId);
        Assert.Equal(1, publisher.PublishCallCount);
        Assert.Single(repository.Publications);
    }

    [Fact]
    public async Task PublishManualAsync_WhenUrlTargetsAnotherOrigin_ShouldRejectWithoutPersisting()
    {
        InMemorySocialPublicationRepository repository = new InMemorySocialPublicationRepository();
        StubSocialPublisher publisher = StubSocialPublisher.Configured();
        SocialPublicationService service = CreateService(repository, publisher);

        ApplicationResult<SocialPublication> result = await service.PublishManualAsync(
            new SocialLinkPublicationRequest(SocialNetwork.Facebook, "Message", "https://example.org/article"),
            "admin-1",
            CancellationToken.None);

        Assert.False(result.IsSuccess);
        Assert.Contains(result.Errors, static error => error.Code == "social-publishing.url.invalid");
        Assert.Empty(repository.Publications);
        Assert.Equal(0, publisher.PublishCallCount);
    }

    [Fact]
    public async Task PublishParkAnnouncementAsync_WhenParkAlreadyHasPublication_ShouldNotPublishTwice()
    {
        InMemorySocialPublicationRepository repository = new InMemorySocialPublicationRepository();
        StubSocialPublisher publisher = StubSocialPublisher.Configured();
        SocialPublicationService service = CreateService(repository, publisher);
        Park park = new Park
        {
            Id = "park-1",
            Name = "Parc Étincelle",
            IsVisible = true,
            Status = ParkStatus.Operating,
            AdminReviewStatus = AdminReviewStatus.Validated,
        };

        SocialPublication? first = await service.PublishParkAnnouncementAsync(park, "admin-1", CancellationToken.None);
        SocialPublication? second = await service.PublishParkAnnouncementAsync(park, "admin-1", CancellationToken.None);

        Assert.NotNull(first);
        Assert.Same(first, second);
        Assert.Equal("facebook:park:park-1", first.DeduplicationKey);
        Assert.Contains("Nouveau parc ajouté sur Amusement-Parks.Fun", first.Message, StringComparison.Ordinal);
        Assert.Contains("New park added to Amusement-Parks.Fun", first.Message, StringComparison.Ordinal);
        Assert.Contains("Tu l’as déjà visité ?", first.Message, StringComparison.Ordinal);
        Assert.Contains("Have you visited it?", first.Message, StringComparison.Ordinal);
        Assert.DoesNotContain("https://amusement-parks.fun/fr/park/park-1/parc-etincelle", first.Message, StringComparison.Ordinal);
        Assert.Contains("en premier commentaire", first.Message, StringComparison.Ordinal);
        Assert.Contains("#AmusementParks", first.Message, StringComparison.Ordinal);
        Assert.Contains("#ThemeParks", first.Message, StringComparison.Ordinal);
        Assert.Equal("https://amusement-parks.fun/fr/park/park-1/parc-etincelle", first.Url);
        Assert.Equal(SocialPublicationFormat.PhotoWithLinkComment, first.Format);
        Assert.Equal("image-park-1", first.ImageId);
        Assert.Equal("facebook-photo-post-1", first.ExternalPostId);
        Assert.Equal("facebook-comment-1", first.ExternalCommentId);
        Assert.Equal(SocialPublicationCommentStatus.Published, first.CommentStatus);
        Assert.Equal(0, publisher.PublishCallCount);
        Assert.Equal(1, publisher.PublishPhotoCallCount);
        Assert.NotNull(publisher.LastPhotoRequest);
        Assert.Equal(
            "https://amusement-parks.fun/api/images/binary/image-park-1/social-preview-v2?expectedOwnerType=PARK&expectedOwnerId=park-1&expectedCategory=PARK",
            publisher.LastPhotoRequest!.ImageUrl);
        Assert.Equal(
            "https://amusement-parks.fun/fr/park/park-1/parc-etincelle",
            publisher.LastPhotoRequest.LinkCommentMessage);
        Assert.Single(repository.Publications);
    }

    [Fact]
    public async Task PublishParkAnnouncementAsync_ShouldKeepStalePageAvailableWhilePublisherPreparesFreshHtml()
    {
        List<string> events = new List<string>();
        InMemorySocialPublicationRepository repository = new InMemorySocialPublicationRepository();
        StubSocialPublisher publisher = StubSocialPublisher.Configured(events);
        RecordingSsrPageCacheInvalidator invalidator = new RecordingSsrPageCacheInvalidator(events);
        SocialPublicationService service = CreateService(repository, publisher, invalidator);
        Park park = new Park
        {
            Id = "park-1",
            Name = "Parc Étincelle",
            IsVisible = true,
            Status = ParkStatus.Operating,
            AdminReviewStatus = AdminReviewStatus.Validated,
        };

        SocialPublication? publication = await service.PublishParkAnnouncementAsync(
            park,
            "admin-1",
            CancellationToken.None);

        Assert.NotNull(publication);
        Assert.Equal(new[] { "invalidate", "publish-photo" }, events);
        SsrPageCacheInvalidationRequest request = Assert.Single(invalidator.Requests);
        Assert.Equal(new[] { "/fr/park/park-1/parc-etincelle" }, request.Paths);
        Assert.Empty(request.Prefixes);
        Assert.False(request.IncludeSeoDocuments);
        Assert.True(request.AllowStale);
        Assert.False(request.Refresh);
    }

    [Fact]
    public async Task RefreshParkAnnouncementPreviewAsync_ShouldKeepStalePageAvailableWhilePublisherPreparesFreshHtml()
    {
        List<string> events = new List<string>();
        InMemorySocialPublicationRepository repository = new InMemorySocialPublicationRepository();
        SocialPublication publication = new SocialPublication
        {
            Id = "publication-1",
            Network = SocialNetwork.Facebook,
            Status = SocialPublicationStatus.Published,
            Trigger = SocialPublicationTrigger.AutomaticParkPublication,
            Message = "Announcement",
            Url = "https://amusement-parks.fun/fr/park/park-1/parc-etincelle",
            SourceEntityType = "Park",
            SourceEntityId = "park-1",
            DeduplicationKey = "facebook:park:park-1",
            ExternalPostId = "123_456",
        };
        repository.Publications.Add(publication);
        StubSocialPublisher publisher = StubSocialPublisher.Configured(events);
        RecordingSsrPageCacheInvalidator invalidator = new RecordingSsrPageCacheInvalidator(events);
        SocialPublicationService service = CreateService(repository, publisher, invalidator);

        ApplicationResult<SocialPublication> result = await service.RefreshParkAnnouncementPreviewAsync(
            "park-1",
            "editor-1",
            CancellationToken.None);

        Assert.True(result.IsSuccess);
        Assert.Same(publication, result.Value);
        Assert.Equal("editor-1", publication.RequestedByUserId);
        Assert.Equal(new[] { "invalidate", "refresh" }, events);
        Assert.Equal(1, publisher.RefreshPreviewCallCount);
        Assert.Equal(publication.Url, publisher.LastRefreshedUrl);
        SsrPageCacheInvalidationRequest request = Assert.Single(invalidator.Requests);
        Assert.Equal(new[] { "/fr/park/park-1/parc-etincelle" }, request.Paths);
        Assert.True(request.AllowStale);
        Assert.False(request.Refresh);
    }

    [Fact]
    public async Task RefreshParkAnnouncementPreviewAsync_WhenParkHasNoAnnouncement_ShouldReturnNotFound()
    {
        InMemorySocialPublicationRepository repository = new InMemorySocialPublicationRepository();
        StubSocialPublisher publisher = StubSocialPublisher.Configured();
        RecordingSsrPageCacheInvalidator invalidator = new RecordingSsrPageCacheInvalidator();
        SocialPublicationService service = CreateService(repository, publisher, invalidator);

        ApplicationResult<SocialPublication> result = await service.RefreshParkAnnouncementPreviewAsync(
            "park-404",
            "editor-1",
            CancellationToken.None);

        Assert.False(result.IsSuccess);
        Assert.Contains(result.Errors, static error => error.Code == "social-publishing.publication.not-found");
        Assert.Equal(0, publisher.RefreshPreviewCallCount);
        Assert.Empty(invalidator.Requests);
    }

    [Fact]
    public async Task PublishParkAnnouncementAsync_WhenPublisherIsDisabled_ShouldRecordRetryableFailure()
    {
        InMemorySocialPublicationRepository repository = new InMemorySocialPublicationRepository();
        StubSocialPublisher publisher = StubSocialPublisher.Disabled();
        SocialPublicationService service = CreateService(repository, publisher);
        Park park = new Park
        {
            Id = "park-1",
            Name = "Test Park",
            IsVisible = true,
            Status = ParkStatus.Operating,
            AdminReviewStatus = AdminReviewStatus.ToReview,
        };

        SocialPublication? publication = await service.PublishParkAnnouncementAsync(park, null, CancellationToken.None);

        Assert.NotNull(publication);
        Assert.Equal(SocialPublicationStatus.Failed, publication.Status);
        Assert.Equal("publisher-not-configured", publication.FailureCode);
        Assert.Equal(0, publisher.PublishCallCount);
    }

    [Fact]
    public async Task PublishParkAnnouncementAsync_WhenFacebookResponseTimesOutAfterPublishing_ShouldReconcileSuccess()
    {
        InMemorySocialPublicationRepository repository = new InMemorySocialPublicationRepository();
        StubSocialPublisher publisher = StubSocialPublisher.Configured();
        publisher.PublishException = new TaskCanceledException("Simulated response timeout.");
        publisher.ReconciliationResult = new SocialPublisherLinkReconciliationResult(
            true,
            true,
            false,
            "123_456",
            "https://www.facebook.com/123/posts/456",
            null,
            null);
        publisher.LinkCommentLookupResult = new SocialPublisherCommentLookupResult(
            true,
            true,
            "facebook-comment-1",
            null,
            null);
        SocialPublicationService service = CreateService(repository, publisher);
        Park park = new Park
        {
            Id = "park-1",
            Name = "Test Park",
            IsVisible = true,
            Status = ParkStatus.Operating,
            AdminReviewStatus = AdminReviewStatus.Validated,
        };

        SocialPublication? publication = await service.PublishParkAnnouncementAsync(
            park,
            "editor-1",
            CancellationToken.None);

        Assert.NotNull(publication);
        Assert.Equal(SocialPublicationStatus.Published, publication.Status);
        Assert.Equal("123_456", publication.ExternalPostId);
        Assert.Equal("facebook-comment-1", publication.ExternalCommentId);
        Assert.Equal(SocialPublicationCommentStatus.Published, publication.CommentStatus);
        Assert.Null(publication.FailureCode);
        Assert.Equal(1, publisher.PublishPhotoCallCount);
        Assert.Equal(1, publisher.ReconcileCallCount);
        Assert.Single(repository.Publications);
    }

    [Fact]
    public async Task RetryAsync_WhenFailedPublicationExists_ShouldPublishSameRecord()
    {
        InMemorySocialPublicationRepository repository = new InMemorySocialPublicationRepository();
        StubSocialPublisher publisher = StubSocialPublisher.Configured();
        SocialPublication failedPublication = new SocialPublication
        {
            Id = "publication-1",
            Network = SocialNetwork.Facebook,
            Status = SocialPublicationStatus.Failed,
            Trigger = SocialPublicationTrigger.Manual,
            Message = "Message",
            Url = "https://amusement-parks.fun/fr/home",
            FailureCode = "old-error",
        };
        repository.Publications.Add(failedPublication);
        SocialPublicationService service = CreateService(repository, publisher);

        ApplicationResult<SocialPublication> result = await service.RetryAsync(
            "publication-1",
            "admin-2",
            CancellationToken.None);

        Assert.True(result.IsSuccess);
        Assert.Equal(SocialPublicationStatus.Published, result.Value!.Status);
        Assert.Equal("admin-2", result.Value.RequestedByUserId);
        Assert.Null(result.Value.FailureCode);
        Assert.Equal(1, publisher.PublishCallCount);
        Assert.Single(repository.Publications);
    }

    [Fact]
    public async Task RetryAsync_WhenReconciledRecordVersionHasChanged_ShouldNotPublish()
    {
        InMemorySocialPublicationRepository repository = new InMemorySocialPublicationRepository();
        SocialPublication failedPublication = new SocialPublication
        {
            Id = "publication-1",
            Network = SocialNetwork.Facebook,
            Status = SocialPublicationStatus.Failed,
            Trigger = SocialPublicationTrigger.Manual,
            Message = "Announcement",
            Url = "https://amusement-parks.fun/fr/home",
            UpdatedAtUtc = new DateTime(2026, 11, 27, 21, 45, 0, DateTimeKind.Utc),
        };
        repository.Publications.Add(failedPublication);
        StubSocialPublisher publisher = StubSocialPublisher.Configured();
        SocialPublicationService service = CreateService(repository, publisher);

        ApplicationResult<SocialPublication> result = await service.RetryAsync(
            "publication-1",
            "editor-1",
            CancellationToken.None,
            new DateTime(2026, 11, 27, 21, 37, 0, DateTimeKind.Utc));

        Assert.False(result.IsSuccess);
        Assert.Equal(SocialPublicationStatus.Failed, failedPublication.Status);
        Assert.Equal(0, publisher.PublishCallCount);
    }

    [Fact]
    public async Task RetryParkAnnouncementAsync_ShouldKeepStalePageAvailableAndPublishSameRecord()
    {
        List<string> events = new List<string>();
        InMemorySocialPublicationRepository repository = new InMemorySocialPublicationRepository();
        SocialPublication failedPublication = new SocialPublication
        {
            Id = "publication-1",
            Network = SocialNetwork.Facebook,
            Status = SocialPublicationStatus.Failed,
            Trigger = SocialPublicationTrigger.AutomaticParkPublication,
            Message = "Announcement",
            Url = "https://amusement-parks.fun/fr/park/park-1/parc-etincelle",
            SourceEntityType = "Park",
            SourceEntityId = "park-1",
            DeduplicationKey = "facebook:park:park-1",
            FailureCode = "publisher-unavailable",
        };
        repository.Publications.Add(failedPublication);
        StubSocialPublisher publisher = StubSocialPublisher.Configured(events);
        RecordingSsrPageCacheInvalidator invalidator = new RecordingSsrPageCacheInvalidator(events);
        SocialPublicationService service = CreateService(repository, publisher, invalidator);

        ApplicationResult<SocialPublication> result = await service.RetryParkAnnouncementAsync(
            "park-1",
            "publication-1",
            "editor-1",
            CancellationToken.None);

        Assert.True(result.IsSuccess);
        Assert.Same(failedPublication, result.Value);
        Assert.Equal(SocialPublicationStatus.Published, failedPublication.Status);
        Assert.Equal(new[] { "invalidate", "publish" }, events);
        Assert.Equal(1, publisher.PublishCallCount);
        Assert.Single(repository.Publications);
        SsrPageCacheInvalidationRequest request = Assert.Single(invalidator.Requests);
        Assert.Equal(new[] { "/fr/park/park-1/parc-etincelle" }, request.Paths);
        Assert.True(request.AllowStale);
        Assert.False(request.Refresh);
    }

    [Fact]
    public async Task RetryParkAnnouncementAsync_WhenRequestsOverlap_ShouldPublishOnlyOnce()
    {
        InMemorySocialPublicationRepository repository = new InMemorySocialPublicationRepository();
        SocialPublication failedPublication = new SocialPublication
        {
            Id = "publication-1",
            Network = SocialNetwork.Facebook,
            Status = SocialPublicationStatus.Failed,
            Trigger = SocialPublicationTrigger.AutomaticParkPublication,
            Message = "Announcement",
            Url = "https://amusement-parks.fun/fr/park/park-1/parc-etincelle",
            SourceEntityType = "Park",
            SourceEntityId = "park-1",
            DeduplicationKey = "facebook:park:park-1",
        };
        repository.Publications.Add(failedPublication);
        StubSocialPublisher publisher = StubSocialPublisher.Configured();
        TaskCompletionSource reconciliationGate = new TaskCompletionSource(
            TaskCreationOptions.RunContinuationsAsynchronously);
        int reconciliationCount = 0;
        publisher.ReconcileAsync = async cancellationToken =>
        {
            if (Interlocked.Increment(ref reconciliationCount) == 2)
            {
                reconciliationGate.SetResult();
            }

            await reconciliationGate.Task.WaitAsync(cancellationToken);
            return publisher.ReconciliationResult;
        };
        SocialPublicationService service = CreateService(repository, publisher);

        Task<ApplicationResult<SocialPublication>> first = service.RetryParkAnnouncementAsync(
            "park-1", "publication-1", "editor-1", CancellationToken.None);
        Task<ApplicationResult<SocialPublication>> second = service.RetryParkAnnouncementAsync(
            "park-1", "publication-1", "editor-2", CancellationToken.None);
        ApplicationResult<SocialPublication>[] results = await Task.WhenAll(first, second);

        Assert.Single(results, static result => result.IsSuccess);
        Assert.Single(results, static result => !result.IsSuccess);
        Assert.Contains(
            results.Single(static result => !result.IsSuccess).Errors,
            static error => error.Code == "social-publishing.publication.retry-not-allowed");
        Assert.Equal(1, publisher.PublishCallCount);
        Assert.Equal(2, publisher.ReconcileCallCount);
        Assert.Equal(SocialPublicationStatus.Published, failedPublication.Status);
    }

    [Fact]
    public async Task RetryAsync_WhenAutomaticParkAnnouncementAlreadyPublished_ShouldReconcileWithoutDuplicate()
    {
        InMemorySocialPublicationRepository repository = new InMemorySocialPublicationRepository();
        SocialPublication failedPublication = new SocialPublication
        {
            Id = "publication-1",
            Network = SocialNetwork.Facebook,
            Status = SocialPublicationStatus.Failed,
            Trigger = SocialPublicationTrigger.AutomaticParkPublication,
            Message = "Announcement",
            Url = "https://amusement-parks.fun/fr/park/park-1/parc-etincelle",
            SourceEntityType = "Park",
            SourceEntityId = "park-1",
            DeduplicationKey = "facebook:park:park-1",
            AttemptedAtUtc = new DateTime(2026, 8, 13, 9, 20, 0, DateTimeKind.Utc),
            FailureCode = "publisher-unavailable",
        };
        repository.Publications.Add(failedPublication);
        StubSocialPublisher publisher = StubSocialPublisher.Configured();
        publisher.ReconciliationResult = new SocialPublisherLinkReconciliationResult(
            true,
            true,
            false,
            "123_456",
            "https://www.facebook.com/123/posts/456",
            null,
            null);
        RecordingSsrPageCacheInvalidator invalidator = new RecordingSsrPageCacheInvalidator();
        SocialPublicationService service = CreateService(repository, publisher, invalidator);

        ApplicationResult<SocialPublication> result = await service.RetryAsync(
            "publication-1",
            "editor-1",
            CancellationToken.None);

        Assert.True(result.IsSuccess);
        Assert.Equal(SocialPublicationStatus.Published, failedPublication.Status);
        Assert.Equal("123_456", failedPublication.ExternalPostId);
        Assert.Equal("https://www.facebook.com/123/posts/456", failedPublication.ExternalPostUrl);
        Assert.Null(failedPublication.FailureCode);
        Assert.Equal(1, publisher.ReconcileCallCount);
        Assert.Equal(0, publisher.PublishCallCount);
        Assert.Empty(invalidator.Requests);
        Assert.Single(repository.Publications);
    }

    [Fact]
    public async Task RetryParkAnnouncementAsync_WhenPublicationIdDoesNotMatch_ShouldRejectWithoutSideEffect()
    {
        InMemorySocialPublicationRepository repository = new InMemorySocialPublicationRepository();
        SocialPublication failedPublication = new SocialPublication
        {
            Id = "publication-1",
            Network = SocialNetwork.Facebook,
            Status = SocialPublicationStatus.Failed,
            Trigger = SocialPublicationTrigger.AutomaticParkPublication,
            Message = "Announcement",
            Url = "https://amusement-parks.fun/fr/park/park-1/parc-etincelle",
            SourceEntityType = "Park",
            SourceEntityId = "park-1",
            DeduplicationKey = "facebook:park:park-1",
        };
        repository.Publications.Add(failedPublication);
        StubSocialPublisher publisher = StubSocialPublisher.Configured();
        RecordingSsrPageCacheInvalidator invalidator = new RecordingSsrPageCacheInvalidator();
        SocialPublicationService service = CreateService(repository, publisher, invalidator);

        ApplicationResult<SocialPublication> result = await service.RetryParkAnnouncementAsync(
            "park-1",
            "publication-other",
            "editor-1",
            CancellationToken.None);

        Assert.False(result.IsSuccess);
        Assert.Contains(result.Errors, static error => error.Code == "social-publishing.publication.not-found");
        Assert.Equal(SocialPublicationStatus.Failed, failedPublication.Status);
        Assert.Equal(0, publisher.PublishCallCount);
        Assert.Empty(invalidator.Requests);
    }

    [Fact]
    public async Task RetryParkAnnouncementAsync_WhenReconciliationIsAmbiguous_ShouldNotRepublish()
    {
        InMemorySocialPublicationRepository repository = new InMemorySocialPublicationRepository();
        SocialPublication failedPublication = new SocialPublication
        {
            Id = "publication-1",
            Network = SocialNetwork.Facebook,
            Status = SocialPublicationStatus.Failed,
            Trigger = SocialPublicationTrigger.AutomaticParkPublication,
            Message = "Announcement",
            Url = "https://amusement-parks.fun/fr/park/park-1/parc-etincelle",
            SourceEntityType = "Park",
            SourceEntityId = "park-1",
            DeduplicationKey = "facebook:park:park-1",
        };
        repository.Publications.Add(failedPublication);
        StubSocialPublisher publisher = StubSocialPublisher.Configured();
        publisher.ReconciliationResult = new SocialPublisherLinkReconciliationResult(
            true,
            false,
            true,
            null,
            null,
            null,
            null);
        RecordingSsrPageCacheInvalidator invalidator = new RecordingSsrPageCacheInvalidator();
        SocialPublicationService service = CreateService(repository, publisher, invalidator);

        ApplicationResult<SocialPublication> result = await service.RetryParkAnnouncementAsync(
            "park-1",
            "publication-1",
            "editor-1",
            CancellationToken.None);

        Assert.False(result.IsSuccess);
        Assert.Contains(
            result.Errors,
            static error => error.Code == "social-publishing.publication.reconciliation-ambiguous");
        Assert.Equal(SocialPublicationStatus.Failed, failedPublication.Status);
        Assert.Equal(1, publisher.ReconcileCallCount);
        Assert.Equal(0, publisher.PublishCallCount);
        Assert.Empty(invalidator.Requests);
    }

    [Fact]
    public async Task UpdateAsync_WhenPublishedPostExists_ShouldUpdateFacebookAndStoredMessage()
    {
        InMemorySocialPublicationRepository repository = new InMemorySocialPublicationRepository();
        StubSocialPublisher publisher = StubSocialPublisher.Configured();
        SocialPublication publication = CreatePublishedPublication();
        repository.Publications.Add(publication);
        SocialPublicationService service = CreateService(repository, publisher);

        ApplicationResult<SocialPublication> result = await service.UpdateAsync(
            publication.Id!,
            " Nouveau texte ",
            "admin-2",
            CancellationToken.None);

        Assert.True(result.IsSuccess);
        Assert.Equal("Nouveau texte", result.Value!.Message);
        Assert.Equal("admin-2", result.Value.RequestedByUserId);
        Assert.NotNull(result.Value.LastSynchronizedAtUtc);
        Assert.Equal(1, publisher.UpdateCallCount);
    }

    [Fact]
    public async Task DeleteAsync_WhenPostWasAlreadyRemovedFromFacebook_ShouldMarkItDeleted()
    {
        InMemorySocialPublicationRepository repository = new InMemorySocialPublicationRepository();
        StubSocialPublisher publisher = StubSocialPublisher.Configured();
        publisher.DeleteResult = new SocialPublisherOperationResult(false, true, null, null);
        SocialPublication publication = CreatePublishedPublication();
        repository.Publications.Add(publication);
        SocialPublicationService service = CreateService(repository, publisher);

        ApplicationResult<SocialPublication> result = await service.DeleteAsync(
            publication.Id!,
            "admin-2",
            CancellationToken.None);

        Assert.True(result.IsSuccess);
        Assert.Equal(SocialPublicationStatus.Deleted, result.Value!.Status);
        Assert.NotNull(result.Value.DeletedAtUtc);
        Assert.Equal(1, publisher.DeleteCallCount);
    }

    [Fact]
    public async Task SynchronizeAsync_WhenTrackedPostNoLongerExists_ShouldMarkItDeleted()
    {
        InMemorySocialPublicationRepository repository = new InMemorySocialPublicationRepository();
        StubSocialPublisher publisher = StubSocialPublisher.Configured();
        publisher.SnapshotResult = new SocialPublisherPostSnapshotResult(true, false, null, null, null, null);
        SocialPublication publication = CreatePublishedPublication();
        repository.Publications.Add(publication);
        SocialPublicationService service = CreateService(repository, publisher);

        SocialPublicationSynchronizationResult result = await service.SynchronizeAsync(25, CancellationToken.None);

        Assert.Equal(1, result.CheckedCount);
        Assert.Equal(1, result.DeletedCount);
        Assert.Equal(SocialPublicationStatus.Deleted, publication.Status);
        Assert.Equal(1, publisher.GetCallCount);
    }

    [Fact]
    public async Task SynchronizeAsync_WhenExternalMessageExceedsLimit_ShouldTrimAndCapBeforePersisting()
    {
        InMemorySocialPublicationRepository repository = new InMemorySocialPublicationRepository();
        StubSocialPublisher publisher = StubSocialPublisher.Configured();
        string expectedMessage = new string('x', SocialPublicationService.MaximumMessageLength);
        publisher.SnapshotResult = new SocialPublisherPostSnapshotResult(
            true,
            true,
            $"  {expectedMessage}x  ",
            "https://www.facebook.com/123/posts/456",
            null,
            null);
        SocialPublication publication = CreatePublishedPublication();
        repository.Publications.Add(publication);
        SocialPublicationService service = CreateService(repository, publisher);

        SocialPublicationSynchronizationResult result = await service.SynchronizeAsync(25, CancellationToken.None);

        Assert.Equal(1, result.CheckedCount);
        Assert.Equal(1, result.UpdatedCount);
        Assert.Equal(expectedMessage, publication.Message);
        Assert.Equal(SocialPublicationService.MaximumMessageLength, publication.Message.Length);
    }

    [Fact]
    public async Task ApplyExternalChangeAsync_WhenExternalMessageExceedsLimit_ShouldTrimAndCapBeforePersisting()
    {
        InMemorySocialPublicationRepository repository = new InMemorySocialPublicationRepository();
        StubSocialPublisher publisher = StubSocialPublisher.Configured();
        string expectedMessage = new string('x', SocialPublicationService.MaximumMessageLength);
        SocialPublication publication = CreatePublishedPublication();
        repository.Publications.Add(publication);
        SocialPublicationService service = CreateService(repository, publisher);

        await service.ApplyExternalChangeAsync(
            SocialNetwork.Facebook,
            new SocialWebhookChange(
                publication.ExternalPostId!,
                SocialWebhookChangeKind.Updated,
                $"  {expectedMessage}x  "),
            CancellationToken.None);

        Assert.Equal(expectedMessage, publication.Message);
        Assert.Equal(SocialPublicationService.MaximumMessageLength, publication.Message.Length);
    }

    [Fact]
    public async Task SynchronizeAsync_WhenLimitCutsSurrogatePair_ShouldPreserveValidUnicode()
    {
        InMemorySocialPublicationRepository repository = new InMemorySocialPublicationRepository();
        StubSocialPublisher publisher = StubSocialPublisher.Configured();
        string expectedMessage = new string('x', SocialPublicationService.MaximumMessageLength - 1);
        publisher.SnapshotResult = new SocialPublisherPostSnapshotResult(
            true,
            true,
            $"{expectedMessage}😀y",
            "https://www.facebook.com/123/posts/456",
            null,
            null);
        SocialPublication publication = CreatePublishedPublication();
        repository.Publications.Add(publication);
        SocialPublicationService service = CreateService(repository, publisher);

        await service.SynchronizeAsync(25, CancellationToken.None);

        Assert.Equal(expectedMessage, publication.Message);
        Assert.Equal(SocialPublicationService.MaximumMessageLength - 1, publication.Message.Length);
    }

    [Fact]
    public async Task PublishManualAsync_WhenFormatIsAbsent_ShouldDefaultToPhotoWithLinkComment()
    {
        InMemorySocialPublicationRepository repository = new InMemorySocialPublicationRepository();
        StubSocialPublisher publisher = StubSocialPublisher.Configured();
        SocialPublicationService service = CreateService(repository, publisher);

        ApplicationResult<SocialPublication> result = await service.PublishManualAsync(
            new SocialLinkPublicationRequest(
                SocialNetwork.Facebook,
                "Un message photo sans lien",
                "https://amusement-parks.fun/fr/park/park-1/test",
                ResolvedImageId: "image-park-1",
                ResolvedImageUrl: "https://amusement-parks.fun/api/images/binary/image-park-1/social-preview-v2"),
            "admin-1",
            CancellationToken.None);

        Assert.True(result.IsSuccess);
        Assert.NotNull(result.Value);
        Assert.Equal(SocialPublicationFormat.PhotoWithLinkComment, result.Value.Format);
        Assert.Equal("image-park-1", result.Value.ImageId);
        Assert.Equal("facebook-photo-post-1", result.Value.ExternalPostId);
        Assert.Equal("facebook-comment-1", result.Value.ExternalCommentId);
        Assert.Equal(SocialPublicationCommentStatus.Published, result.Value.CommentStatus);
        Assert.Equal(0, publisher.PublishCallCount);
        Assert.Equal(1, publisher.PublishPhotoCallCount);
        Assert.NotNull(publisher.LastPhotoRequest);
        Assert.Equal(
            "https://amusement-parks.fun/fr/park/park-1/test",
            publisher.LastPhotoRequest!.LinkCommentMessage);
        Assert.Single(repository.Publications);
    }

    [Fact]
    public async Task PublishManualAsync_WhenPhotoHasNoImage_ShouldFailExplicitlyWithoutCallingPublisher()
    {
        InMemorySocialPublicationRepository repository = new InMemorySocialPublicationRepository();
        StubSocialPublisher publisher = StubSocialPublisher.Configured();
        SocialPublicationService service = CreateService(repository, publisher);

        ApplicationResult<SocialPublication> result = await service.PublishManualAsync(
            new SocialLinkPublicationRequest(
                SocialNetwork.Facebook,
                "Un message photo sans image",
                "https://amusement-parks.fun/fr/park/park-1/test",
                Format: SocialPublicationFormat.PhotoWithLinkComment),
            "admin-1",
            CancellationToken.None);

        Assert.True(result.IsSuccess);
        Assert.NotNull(result.Value);
        Assert.Equal(SocialPublicationStatus.Failed, result.Value.Status);
        Assert.Equal("photo-image-missing", result.Value.FailureCode);
        Assert.Equal(SocialPublicationFormat.PhotoWithLinkComment, result.Value.Format);
        Assert.Equal(0, publisher.PublishCallCount);
        Assert.Equal(0, publisher.PublishPhotoCallCount);
        Assert.Single(repository.Publications);
    }

    [Fact]
    public async Task RetryAsync_WhenPhotoCommentIsMissing_ShouldPublishOnlyTheComment()
    {
        InMemorySocialPublicationRepository repository = new InMemorySocialPublicationRepository();
        SocialPublication failedPublication = new SocialPublication
        {
            Id = "publication-1",
            Network = SocialNetwork.Facebook,
            Status = SocialPublicationStatus.Failed,
            Trigger = SocialPublicationTrigger.Manual,
            Message = "Un message photo sans lien",
            Url = "https://amusement-parks.fun/fr/park/park-1/test",
            Format = SocialPublicationFormat.PhotoWithLinkComment,
            ImageId = "image-park-1",
            ExternalPostId = "123_789",
            ExternalPostUrl = "https://www.facebook.com/123_789",
            CommentStatus = SocialPublicationCommentStatus.Missing,
            FailureCode = "link-comment-missing",
        };
        repository.Publications.Add(failedPublication);
        StubSocialPublisher publisher = StubSocialPublisher.Configured();
        SocialPublicationService service = CreateService(repository, publisher);

        ApplicationResult<SocialPublication> result = await service.RetryAsync(
            "publication-1",
            "admin-2",
            CancellationToken.None);

        Assert.True(result.IsSuccess);
        Assert.Equal(SocialPublicationStatus.Published, failedPublication.Status);
        Assert.Equal("facebook-comment-1", failedPublication.ExternalCommentId);
        Assert.Equal(SocialPublicationCommentStatus.Published, failedPublication.CommentStatus);
        Assert.Null(failedPublication.FailureCode);
        Assert.Equal(0, publisher.PublishPhotoCallCount);
        Assert.Equal(0, publisher.PublishCallCount);
        Assert.Equal(1, publisher.PublishLinkCommentCallCount);
        Assert.Single(repository.Publications);
    }

    [Fact]
    public async Task RetryAsync_WhenPhotoCommentAlreadyExists_ShouldNotDuplicateIt()
    {
        InMemorySocialPublicationRepository repository = new InMemorySocialPublicationRepository();
        SocialPublication failedPublication = new SocialPublication
        {
            Id = "publication-1",
            Network = SocialNetwork.Facebook,
            Status = SocialPublicationStatus.Failed,
            Trigger = SocialPublicationTrigger.Manual,
            Message = "Un message photo sans lien",
            Url = "https://amusement-parks.fun/fr/park/park-1/test",
            Format = SocialPublicationFormat.PhotoWithLinkComment,
            ImageId = "image-park-1",
            ExternalPostId = "123_789",
            ExternalPostUrl = "https://www.facebook.com/123_789",
            CommentStatus = SocialPublicationCommentStatus.Missing,
            FailureCode = "link-comment-missing",
        };
        repository.Publications.Add(failedPublication);
        StubSocialPublisher publisher = StubSocialPublisher.Configured();
        publisher.LinkCommentLookupResult = new SocialPublisherCommentLookupResult(
            true,
            true,
            "facebook-comment-existing",
            null,
            null);
        SocialPublicationService service = CreateService(repository, publisher);

        ApplicationResult<SocialPublication> result = await service.RetryAsync(
            "publication-1",
            "admin-2",
            CancellationToken.None);

        Assert.True(result.IsSuccess);
        Assert.Equal(SocialPublicationStatus.Published, failedPublication.Status);
        Assert.Equal("facebook-comment-existing", failedPublication.ExternalCommentId);
        Assert.Equal(SocialPublicationCommentStatus.Published, failedPublication.CommentStatus);
        Assert.Equal(1, publisher.FindLinkCommentCallCount);
        Assert.Equal(0, publisher.PublishLinkCommentCallCount);
        Assert.Equal(0, publisher.PublishPhotoCallCount);
        Assert.Single(repository.Publications);
    }

    [Fact]
    public async Task PublishParkAnnouncementAsync_WhenLinkFormatIsExplicit_ShouldKeepLinkBehavior()
    {
        InMemorySocialPublicationRepository repository = new InMemorySocialPublicationRepository();
        StubSocialPublisher publisher = StubSocialPublisher.Configured();
        SocialPublicationService service = CreateService(repository, publisher);
        Park park = new Park
        {
            Id = "park-1",
            Name = "Parc Étincelle",
            IsVisible = true,
            Status = ParkStatus.Operating,
            AdminReviewStatus = AdminReviewStatus.Validated,
        };

        SocialPublication? publication = await service.PublishParkAnnouncementAsync(
            park,
            "admin-1",
            CancellationToken.None,
            SocialPublicationFormat.Link);

        Assert.NotNull(publication);
        Assert.Equal(SocialPublicationStatus.Published, publication.Status);
        Assert.Equal(SocialPublicationFormat.Link, publication.Format);
        Assert.Contains("https://amusement-parks.fun/fr/park/park-1/parc-etincelle", publication.Message, StringComparison.Ordinal);
        Assert.Equal(SocialPublicationCommentStatus.NotApplicable, publication.CommentStatus);
        Assert.Equal(1, publisher.PublishCallCount);
        Assert.Equal(0, publisher.PublishPhotoCallCount);
        Assert.Single(repository.Publications);
    }

    [Fact]
    public async Task PublishParkAnnouncementAsync_WhenParkHasNoEligibleImage_ShouldFailExplicitly()
    {
        InMemorySocialPublicationRepository repository = new InMemorySocialPublicationRepository();
        StubSocialPublisher publisher = StubSocialPublisher.Configured();
        SocialPublicationService service = CreateService(repository, publisher, null, CreateEmptyImageResolver());
        Park park = new Park
        {
            Id = "park-1",
            Name = "Parc Étincelle",
            IsVisible = true,
            Status = ParkStatus.Operating,
            AdminReviewStatus = AdminReviewStatus.Validated,
        };

        SocialPublication? publication = await service.PublishParkAnnouncementAsync(park, "admin-1", CancellationToken.None);

        Assert.NotNull(publication);
        Assert.Equal(SocialPublicationStatus.Failed, publication.Status);
        Assert.Equal("photo-image-missing", publication.FailureCode);
        Assert.Equal(SocialPublicationFormat.PhotoWithLinkComment, publication.Format);
        Assert.Equal(0, publisher.PublishCallCount);
        Assert.Equal(0, publisher.PublishPhotoCallCount);
        Assert.Single(repository.Publications);
    }

    private static SocialPublicationImageResolver CreateEmptyImageResolver()
    {
        Mock<IImageRepository> images = new Mock<IImageRepository>(MockBehavior.Loose);
        images.Setup(repository => repository.GetPageAsync(
                It.IsAny<int>(),
                It.IsAny<int>(),
                It.IsAny<ImageSearchCriteria>(),
                It.IsAny<CancellationToken>()))
            .ReturnsAsync(new PagedResult<Image>(Array.Empty<Image>(), 1, 24, 0));
        return new SocialPublicationImageResolver(images.Object, new StubPublicSeoContextProvider());
    }

    private static SocialPublication CreatePublishedPublication()
    {
        return new SocialPublication
        {
            Id = "publication-1",
            Network = SocialNetwork.Facebook,
            Status = SocialPublicationStatus.Published,
            Trigger = SocialPublicationTrigger.Manual,
            Message = "Message",
            Url = "https://amusement-parks.fun/fr/home",
            ExternalPostId = "123_456",
            ExternalPostUrl = "https://www.facebook.com/123/posts/456",
        };
    }

    private static SocialPublicationService CreateService(
        InMemorySocialPublicationRepository repository,
        StubSocialPublisher publisher,
        ISsrPageCacheInvalidator? ssrPageCacheInvalidator = null)
    {
        return CreateService(repository, publisher, ssrPageCacheInvalidator, CreateImageResolver());
    }

    private static SocialPublicationService CreateService(
        InMemorySocialPublicationRepository repository,
        StubSocialPublisher publisher,
        ISsrPageCacheInvalidator? ssrPageCacheInvalidator,
        SocialPublicationImageResolver imageResolver)
    {
        return new SocialPublicationService(
            repository,
            new[] { publisher },
            new StubPublicSeoContextProvider(),
            ssrPageCacheInvalidator ?? new RecordingSsrPageCacheInvalidator(),
            new SocialPublicationReconciler(
                repository,
                NullLogger<SocialPublicationReconciler>.Instance),
            imageResolver);
    }

    private static SocialPublicationImageResolver CreateImageResolver()
    {
        Mock<IImageRepository> images = new Mock<IImageRepository>(MockBehavior.Loose);
        images.Setup(repository => repository.GetPageAsync(
                It.IsAny<int>(),
                It.IsAny<int>(),
                It.IsAny<ImageSearchCriteria>(),
                It.IsAny<CancellationToken>()))
            .ReturnsAsync(new PagedResult<Image>(
                new[]
                {
                    new Image
                    {
                        Id = "image-park-1",
                        OwnerId = "park-1",
                        OwnerType = ImageOwnerType.Park,
                        Category = ImageCategory.Park,
                        IsPublished = true,
                        IsCurrent = true,
                        Width = 1200,
                        Height = 630,
                    },
                },
                1,
                24,
                1));
        images.Setup(repository => repository.GetByIdAsync("image-park-1", It.IsAny<CancellationToken>()))
            .ReturnsAsync(new Image
            {
                Id = "image-park-1",
                OwnerId = "park-1",
                OwnerType = ImageOwnerType.Park,
                Category = ImageCategory.Park,
                IsPublished = true,
                IsCurrent = true,
                Width = 1200,
                Height = 630,
            });
        return new SocialPublicationImageResolver(images.Object, new StubPublicSeoContextProvider());
    }

}
