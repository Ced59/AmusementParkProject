using System.Net;
using AmusementPark.Application.Features.Seo.Models;
using AmusementPark.Application.Features.Seo.Ports;
using AmusementPark.Application.Features.SocialPublishing.Contracts;
using AmusementPark.Core.Domain.SocialPublishing;
using AmusementPark.Infrastructure.Configuration.SocialPublishing;
using AmusementPark.Infrastructure.Services.SocialPublishing;
using Xunit;

namespace AmusementPark.Infrastructure.Tests.Services.SocialPublishing;

public sealed class FacebookPageSocialPublisherTests
{
    [Fact]
    public async Task PublishLinkAsync_WhenFacebookAcceptsPost_ShouldUsePageFeedAndBearerToken()
    {
        RecordingHttpMessageHandler handler = new RecordingHttpMessageHandler(
            HttpStatusCode.OK,
            "{\"id\":\"123_456\"}");
        FacebookPageSocialPublisher publisher = new FacebookPageSocialPublisher(
            new StubHttpClientFactory(handler),
            new StubPublicSeoContextProvider(),
            CreateSettings());

        SocialPublisherResult result = await publisher.PublishLinkAsync(
            new SocialPublisherRequest("Bilingual message", "https://amusement-parks.fun/fr/park/park-1/test"),
            CancellationToken.None);

        Assert.True(result.IsSuccess);
        Assert.Equal("123_456", result.ExternalPostId);
        Assert.Equal(1, handler.PagePreparationCallCount);
        Assert.True(handler.PagePreparationBodyRead);
        Assert.Equal(
            new[]
            {
                "https://amusement-parks.fun/fr/park/park-1/test",
                "https://graph.facebook.com/v24.0/123/feed",
            },
            handler.RequestUris);
        Assert.Equal("https://graph.facebook.com/v24.0/123/feed", handler.RequestUri);
        Assert.Equal("Bearer", handler.AuthorizationScheme);
        Assert.Equal("secret-page-token", handler.AuthorizationParameter);
        Assert.Contains("message=Bilingual+message", handler.RequestBody, StringComparison.Ordinal);
        Assert.Contains("link=https%3A%2F%2Famusement-parks.fun%2Ffr%2Fpark%2Fpark-1%2Ftest", handler.RequestBody, StringComparison.Ordinal);
    }

    [Fact]
    public async Task PublishLinkAsync_WhenFacebookReturnsGraphError_ShouldReturnSanitizedFailure()
    {
        RecordingHttpMessageHandler handler = new RecordingHttpMessageHandler(
            HttpStatusCode.BadRequest,
            "{\"error\":{\"message\":\"Token expired\",\"code\":190,\"error_subcode\":463}}");
        FacebookPageSocialPublisher publisher = new FacebookPageSocialPublisher(
            new StubHttpClientFactory(handler),
            new StubPublicSeoContextProvider(),
            CreateSettings());

        SocialPublisherResult result = await publisher.PublishLinkAsync(
            new SocialPublisherRequest("Message", "https://amusement-parks.fun/en/home"),
            CancellationToken.None);

        Assert.False(result.IsSuccess);
        Assert.Equal("190/463", result.FailureCode);
        Assert.Equal("Token expired", result.FailureMessage);
        Assert.DoesNotContain("secret-page-token", result.FailureMessage, StringComparison.Ordinal);
    }

    [Fact]
    public async Task UpdatePostAsync_WhenFacebookAcceptsChange_ShouldTargetTrackedPost()
    {
        RecordingHttpMessageHandler handler = new RecordingHttpMessageHandler(HttpStatusCode.OK, "{\"success\":true}");
        FacebookPageSocialPublisher publisher = new FacebookPageSocialPublisher(
            new StubHttpClientFactory(handler),
            new StubPublicSeoContextProvider(),
            CreateSettings());

        SocialPublisherOperationResult result = await publisher.UpdatePostAsync(
            "123_456",
            "Updated message",
            CancellationToken.None);

        Assert.True(result.IsSuccess);
        Assert.Equal(HttpMethod.Post, handler.Method);
        Assert.Equal("https://graph.facebook.com/v24.0/123_456", handler.RequestUri);
        Assert.Contains("message=Updated+message", handler.RequestBody, StringComparison.Ordinal);
    }

    [Fact]
    public async Task RefreshLinkPreviewAsync_WhenFacebookAcceptsScrape_ShouldUseGraphRootAndBearerToken()
    {
        RecordingHttpMessageHandler handler = new RecordingHttpMessageHandler(
            HttpStatusCode.OK,
            "{\"url\":\"https://amusement-parks.fun/fr/park/park-1/test\"}");
        StubHttpClientFactory httpClientFactory = new StubHttpClientFactory(handler);
        FacebookPageSocialPublisher publisher = new FacebookPageSocialPublisher(
            httpClientFactory,
            new StubPublicSeoContextProvider(),
            CreateSettings());

        SocialPublisherOperationResult result = await publisher.RefreshLinkPreviewAsync(
            "https://amusement-parks.fun/fr/park/park-1/test",
            CancellationToken.None);

        Assert.True(result.IsSuccess);
        Assert.Equal(
            new[]
            {
                FacebookPageSocialPublisher.PreviewPagePreparationHttpClientName,
                FacebookPageSocialPublisher.PreviewRefreshHttpClientName,
            },
            httpClientFactory.ClientNames);
        Assert.Equal(FacebookPageSocialPublisher.PreviewRefreshHttpClientName, httpClientFactory.LastClientName);
        Assert.Equal(1, handler.PagePreparationCallCount);
        Assert.True(handler.WarmupRequested);
        Assert.True(handler.WarmupRefreshRequested);
        Assert.Equal(HttpMethod.Post, handler.Method);
        Assert.Equal("https://graph.facebook.com/v24.0/", handler.RequestUri);
        Assert.Equal("Bearer", handler.AuthorizationScheme);
        Assert.Equal("secret-page-token", handler.AuthorizationParameter);
        Assert.Contains(
            "id=https%3A%2F%2Famusement-parks.fun%2Ffr%2Fpark%2Fpark-1%2Ftest",
            handler.RequestBody,
            StringComparison.Ordinal);
        Assert.Contains("scrape=true", handler.RequestBody, StringComparison.Ordinal);
    }

    [Fact]
    public async Task RefreshLinkPreviewAsync_WhenFreshSsrHtmlIsNotSeoReady_ShouldNotAskFacebookToScrape()
    {
        RecordingHttpMessageHandler handler = new RecordingHttpMessageHandler(
            HttpStatusCode.OK,
            "{}",
            pageSeoReady: false);
        StubHttpClientFactory httpClientFactory = new StubHttpClientFactory(handler);
        FacebookPageSocialPublisher publisher = new FacebookPageSocialPublisher(
            httpClientFactory,
            new StubPublicSeoContextProvider(),
            CreateSettings());

        SocialPublisherOperationResult result = await publisher.RefreshLinkPreviewAsync(
            "https://amusement-parks.fun/fr/park/park-1/test",
            CancellationToken.None);

        Assert.False(result.IsSuccess);
        Assert.Equal("preview-page-not-ready", result.FailureCode);
        Assert.Equal(1, handler.PagePreparationCallCount);
        Assert.Equal(0, handler.GraphCallCount);
        Assert.Equal(
            new[] { FacebookPageSocialPublisher.PreviewPagePreparationHttpClientName },
            httpClientFactory.ClientNames);
    }

    [Fact]
    public async Task PublishLinkAsync_WhenForcedRefreshOverloadsSsr_ShouldUseReadyCachedPage()
    {
        RecordingHttpMessageHandler handler = new RecordingHttpMessageHandler(
            HttpStatusCode.OK,
            "{\"id\":\"123_456\"}",
            failRefreshAsOverload: true);
        FacebookPageSocialPublisher publisher = new FacebookPageSocialPublisher(
            new StubHttpClientFactory(handler),
            new StubPublicSeoContextProvider(),
            CreateSettings());

        SocialPublisherResult result = await publisher.PublishLinkAsync(
            new SocialPublisherRequest(
                "Message",
                "https://amusement-parks.fun/fr/attraction/attraction-1/test"),
            CancellationToken.None);

        Assert.True(result.IsSuccess);
        Assert.Equal(2, handler.PagePreparationCallCount);
        Assert.Equal(1, handler.RefreshPagePreparationCallCount);
        Assert.True(handler.PagePreparationBodyRead);
        Assert.Equal(1, handler.GraphCallCount);
    }

    [Fact]
    public async Task PublishLinkAsync_WhenCachedPageIsAlsoUnready_ShouldNotPost()
    {
        RecordingHttpMessageHandler handler = new RecordingHttpMessageHandler(
            HttpStatusCode.OK,
            "{}",
            pageSeoReady: false,
            failRefreshAsOverload: true);
        FacebookPageSocialPublisher publisher = new FacebookPageSocialPublisher(
            new StubHttpClientFactory(handler),
            new StubPublicSeoContextProvider(),
            CreateSettings());

        SocialPublisherResult result = await publisher.PublishLinkAsync(
            new SocialPublisherRequest(
                "Message",
                "https://amusement-parks.fun/fr/attraction/attraction-1/test"),
            CancellationToken.None);

        Assert.False(result.IsSuccess);
        Assert.Equal("preview-page-not-ready", result.FailureCode);
        Assert.Equal(2, handler.PagePreparationCallCount);
        Assert.Equal(0, handler.GraphCallCount);
    }

    [Fact]
    public async Task PublishLinkAsync_WhenPreparedPageBodyIsIncomplete_ShouldNotPublish()
    {
        RecordingHttpMessageHandler handler = new RecordingHttpMessageHandler(
            HttpStatusCode.OK,
            "{}",
            failPageBodyRead: true);
        FacebookPageSocialPublisher publisher = new FacebookPageSocialPublisher(
            new StubHttpClientFactory(handler),
            new StubPublicSeoContextProvider(),
            CreateSettings());

        SocialPublisherResult result = await publisher.PublishLinkAsync(
            new SocialPublisherRequest(
                "Message",
                "https://amusement-parks.fun/fr/park/park-1/test"),
            CancellationToken.None);

        Assert.False(result.IsSuccess);
        Assert.Equal("preview-page-unavailable", result.FailureCode);
        Assert.True(handler.PagePreparationBodyRead);
        Assert.Equal(0, handler.GraphCallCount);
    }

    [Fact]
    public async Task PublishLinkAsync_WhenLinkTargetsAnotherSite_ShouldNotPrepareIt()
    {
        RecordingHttpMessageHandler handler = new RecordingHttpMessageHandler(
            HttpStatusCode.OK,
            "{\"id\":\"123_456\"}");
        StubHttpClientFactory httpClientFactory = new StubHttpClientFactory(handler);
        FacebookPageSocialPublisher publisher = new FacebookPageSocialPublisher(
            httpClientFactory,
            new StubPublicSeoContextProvider(),
            CreateSettings());

        SocialPublisherResult result = await publisher.PublishLinkAsync(
            new SocialPublisherRequest("External link", "https://example.com/article"),
            CancellationToken.None);

        Assert.True(result.IsSuccess);
        Assert.Equal(0, handler.PagePreparationCallCount);
        Assert.Equal(1, handler.GraphCallCount);
        Assert.Equal(
            new[] { FacebookPageSocialPublisher.HttpClientName },
            httpClientFactory.ClientNames);
    }

    [Fact]
    public async Task DeletePostAsync_WhenPostNoLongerExists_ShouldReturnMissingResult()
    {
        RecordingHttpMessageHandler handler = new RecordingHttpMessageHandler(
            HttpStatusCode.BadRequest,
            "{\"error\":{\"message\":\"Unsupported get request\",\"code\":100,\"error_subcode\":33}}");
        FacebookPageSocialPublisher publisher = new FacebookPageSocialPublisher(
            new StubHttpClientFactory(handler),
            new StubPublicSeoContextProvider(),
            CreateSettings());

        SocialPublisherOperationResult result = await publisher.DeletePostAsync("123_456", CancellationToken.None);

        Assert.True(result.IsMissing);
        Assert.Equal(HttpMethod.Delete, handler.Method);
    }

    [Fact]
    public async Task GetPostAsync_WhenFacebookReturnsPost_ShouldMapSnapshot()
    {
        RecordingHttpMessageHandler handler = new RecordingHttpMessageHandler(
            HttpStatusCode.OK,
            "{\"id\":\"123_456\",\"message\":\"Facebook text\",\"permalink_url\":\"https://facebook.test/post\"}");
        FacebookPageSocialPublisher publisher = new FacebookPageSocialPublisher(
            new StubHttpClientFactory(handler),
            new StubPublicSeoContextProvider(),
            CreateSettings());

        SocialPublisherPostSnapshotResult result = await publisher.GetPostAsync("123_456", CancellationToken.None);

        Assert.True(result.IsSuccess);
        Assert.True(result.Exists);
        Assert.Equal("Facebook text", result.Message);
        Assert.Equal("https://facebook.test/post", result.ExternalPostUrl);
        Assert.Contains("fields=id,message,permalink_url", handler.RequestUri, StringComparison.Ordinal);
    }

    [Fact]
    public async Task ReconcilePublishedLinkAsync_WhenExactRecentMessageExists_ShouldReturnExistingPost()
    {
        RecordingHttpMessageHandler handler = new RecordingHttpMessageHandler(
            HttpStatusCode.OK,
            "{\"data\":[{\"id\":\"123_456\",\"message\":\"Exact message\","
                + "\"permalink_url\":\"https://www.facebook.com/123/posts/456\","
                + "\"created_time\":\"2026-08-13T09:21:00+0000\"}]}");
        FacebookPageSocialPublisher publisher = new FacebookPageSocialPublisher(
            new StubHttpClientFactory(handler),
            new StubPublicSeoContextProvider(),
            CreateSettings());

        SocialPublisherLinkReconciliationResult result = await publisher.ReconcilePublishedLinkAsync(
            new SocialPublisherLinkReconciliationRequest(
                "Exact message",
                new DateTime(2026, 8, 13, 9, 20, 0, DateTimeKind.Utc)),
            CancellationToken.None);

        Assert.True(result.IsSuccess);
        Assert.True(result.IsFound);
        Assert.False(result.IsAmbiguous);
        Assert.Equal("123_456", result.ExternalPostId);
        Assert.Equal("https://www.facebook.com/123/posts/456", result.ExternalPostUrl);
        Assert.Contains("/123/published_posts?", handler.RequestUri, StringComparison.Ordinal);
        Assert.Contains("since=1786612680", handler.RequestUri, StringComparison.Ordinal);
        Assert.Contains("until=1786613400", handler.RequestUri, StringComparison.Ordinal);
        Assert.Equal("Bearer", handler.AuthorizationScheme);
        Assert.Equal("secret-page-token", handler.AuthorizationParameter);
    }

    [Fact]
    public async Task ReconcilePublishedLinkAsync_WhenMatchIsOnNextPage_ShouldFollowCursorBeforeReturning()
    {
        RecordingHttpMessageHandler handler = new RecordingHttpMessageHandler(
            HttpStatusCode.OK,
            "{}",
            graphResponseBodies: new[]
            {
                "{\"data\":[],\"paging\":{\"cursors\":{\"after\":\"cursor-1\"},"
                    + "\"next\":\"https://graph.facebook.com/v24.0/123/published_posts?after=cursor-1\"}}",
                "{\"data\":[{\"id\":\"123_456\",\"message\":\"Exact message\","
                    + "\"permalink_url\":\"https://www.facebook.com/123/posts/456\","
                    + "\"created_time\":\"2026-08-13T09:21:00+0000\"}]}",
            });
        FacebookPageSocialPublisher publisher = new FacebookPageSocialPublisher(
            new StubHttpClientFactory(handler),
            new StubPublicSeoContextProvider(),
            CreateSettings());

        SocialPublisherLinkReconciliationResult result = await publisher.ReconcilePublishedLinkAsync(
            new SocialPublisherLinkReconciliationRequest(
                "Exact message",
                new DateTime(2026, 8, 13, 9, 20, 0, DateTimeKind.Utc)),
            CancellationToken.None);

        Assert.True(result.IsSuccess);
        Assert.True(result.IsFound);
        Assert.Equal("123_456", result.ExternalPostId);
        Assert.Equal(2, handler.GraphCallCount);
        Assert.Contains("after=cursor-1", handler.RequestUris[1], StringComparison.Ordinal);
    }

    [Fact]
    public async Task PublishPhotoWithLinkCommentAsync_WhenFacebookAcceptsPhotoAndComment_ShouldUsePostIdAndCommentCanonicalUrl()
    {
        RecordingHttpMessageHandler handler = new RecordingHttpMessageHandler(
            HttpStatusCode.OK,
            "{}",
            graphResponseBodies: new[]
            {
                "{\"id\":\"photo-1\",\"post_id\":\"123_789\"}",
                "{\"id\":\"comment-9\"}",
            });
        FacebookPageSocialPublisher publisher = new FacebookPageSocialPublisher(
            new StubHttpClientFactory(handler),
            new StubPublicSeoContextProvider(),
            CreateSettings());

        SocialPublisherResult result = await publisher.PublishPhotoWithLinkCommentAsync(
            new SocialPublisherRequest(
                "Photo message without link",
                "https://amusement-parks.fun/fr/park/park-1/test",
                SocialPublicationFormat.PhotoWithLinkComment,
                "https://amusement-parks.fun/api/images/binary/image-1/social-preview-v2",
                "https://amusement-parks.fun/fr/park/park-1/test"),
            CancellationToken.None);

        Assert.True(result.IsSuccess);
        Assert.Equal("123_789", result.ExternalPostId);
        Assert.Equal("comment-9", result.ExternalCommentId);
        Assert.Equal(2, handler.GraphCallCount);
        Assert.Equal(0, handler.PagePreparationCallCount);
        Assert.Contains(
            handler.RequestUris,
            static uri => uri == "https://graph.facebook.com/v24.0/123/photos");
        Assert.Equal("https://graph.facebook.com/v24.0/123_789/comments", handler.RequestUri);
        Assert.Contains(
            "message=https%3A%2F%2Famusement-parks.fun%2Ffr%2Fpark%2Fpark-1%2Ftest",
            handler.RequestBody,
            StringComparison.Ordinal);
        Assert.Equal("Bearer", handler.AuthorizationScheme);
        Assert.Equal("secret-page-token", handler.AuthorizationParameter);
    }

    [Fact]
    public async Task PublishPhotoWithLinkCommentAsync_WhenCommentFails_ShouldKeepPostAndReportMissingComment()
    {
        RecordingHttpMessageHandler handler = new RecordingHttpMessageHandler(
            HttpStatusCode.OK,
            "{}",
            graphResponseBodies: new[]
            {
                "{\"id\":\"photo-1\",\"post_id\":\"123_789\"}",
                "{\"error\":{\"message\":\"Comment failed\",\"code\":100}}",
            });
        FacebookPageSocialPublisher publisher = new FacebookPageSocialPublisher(
            new StubHttpClientFactory(handler),
            new StubPublicSeoContextProvider(),
            CreateSettings());

        SocialPublisherResult result = await publisher.PublishPhotoWithLinkCommentAsync(
            new SocialPublisherRequest(
                "Photo message without link",
                "https://amusement-parks.fun/fr/park/park-1/test",
                SocialPublicationFormat.PhotoWithLinkComment,
                "https://amusement-parks.fun/api/images/binary/image-1/social-preview-v2",
                "https://amusement-parks.fun/fr/park/park-1/test"),
            CancellationToken.None);

        Assert.False(result.IsSuccess);
        Assert.Equal("link-comment-missing", result.FailureCode);
        Assert.Equal("123_789", result.ExternalPostId);
        Assert.Equal(2, handler.GraphCallCount);
    }

    [Fact]
    public async Task PublishPhotoWithLinkCommentAsync_WhenGraphOmitsPostId_ShouldFailWithoutCommenting()
    {
        RecordingHttpMessageHandler handler = new RecordingHttpMessageHandler(
            HttpStatusCode.OK,
            "{\"id\":\"photo-1\"}");
        FacebookPageSocialPublisher publisher = new FacebookPageSocialPublisher(
            new StubHttpClientFactory(handler),
            new StubPublicSeoContextProvider(),
            CreateSettings());

        SocialPublisherResult result = await publisher.PublishPhotoWithLinkCommentAsync(
            new SocialPublisherRequest(
                "Photo message without link",
                "https://amusement-parks.fun/fr/park/park-1/test",
                SocialPublicationFormat.PhotoWithLinkComment,
                "https://amusement-parks.fun/api/images/binary/image-1/social-preview-v2",
                "https://amusement-parks.fun/fr/park/park-1/test"),
            CancellationToken.None);

        Assert.False(result.IsSuccess);
        Assert.Equal("facebook-invalid-response", result.FailureCode);
        Assert.Equal(1, handler.GraphCallCount);
    }

    [Fact]
    public async Task PublishPhotoWithLinkCommentAsync_WhenImageIsMissing_ShouldFailWithoutCallingGraph()
    {
        RecordingHttpMessageHandler handler = new RecordingHttpMessageHandler(
            HttpStatusCode.OK,
            "{}");
        FacebookPageSocialPublisher publisher = new FacebookPageSocialPublisher(
            new StubHttpClientFactory(handler),
            new StubPublicSeoContextProvider(),
            CreateSettings());

        SocialPublisherResult result = await publisher.PublishPhotoWithLinkCommentAsync(
            new SocialPublisherRequest(
                "Photo message without link",
                "https://amusement-parks.fun/fr/park/park-1/test",
                SocialPublicationFormat.PhotoWithLinkComment,
                null,
                "https://amusement-parks.fun/fr/park/park-1/test"),
            CancellationToken.None);

        Assert.False(result.IsSuccess);
        Assert.Equal("photo-image-missing", result.FailureCode);
        Assert.Equal(0, handler.GraphCallCount);
    }

    [Fact]
    public async Task FindLinkCommentAsync_WhenPageCommentMatches_ShouldReturnCommentId()
    {
        RecordingHttpMessageHandler handler = new RecordingHttpMessageHandler(
            HttpStatusCode.OK,
            "{\"data\":[{\"id\":\"comment-9\",\"message\":\"https://amusement-parks.fun/fr/park/park-1/test\",\"from\":{\"id\":\"123\"}}]}");
        FacebookPageSocialPublisher publisher = new FacebookPageSocialPublisher(
            new StubHttpClientFactory(handler),
            new StubPublicSeoContextProvider(),
            CreateSettings());

        SocialPublisherCommentLookupResult result = await publisher.FindLinkCommentAsync(
            "123_789",
            "https://amusement-parks.fun/fr/park/park-1/test",
            CancellationToken.None);

        Assert.True(result.IsSuccess);
        Assert.True(result.IsFound);
        Assert.Equal("comment-9", result.ExternalCommentId);
        Assert.Contains("/123_789/comments?", handler.RequestUri, StringComparison.Ordinal);
    }

    [Fact]
    public async Task FindLinkCommentAsync_WhenNoPageCommentMatches_ShouldReportNotFound()
    {
        RecordingHttpMessageHandler handler = new RecordingHttpMessageHandler(
            HttpStatusCode.OK,
            "{\"data\":[{\"id\":\"comment-2\",\"message\":\"Autre texte\",\"from\":{\"id\":\"123\"}},{\"id\":\"comment-3\",\"message\":\"https://amusement-parks.fun/fr/park/park-1/test\",\"from\":{\"id\":\"999\"}}]}");
        FacebookPageSocialPublisher publisher = new FacebookPageSocialPublisher(
            new StubHttpClientFactory(handler),
            new StubPublicSeoContextProvider(),
            CreateSettings());

        SocialPublisherCommentLookupResult result = await publisher.FindLinkCommentAsync(
            "123_789",
            "https://amusement-parks.fun/fr/park/park-1/test",
            CancellationToken.None);

        Assert.True(result.IsSuccess);
        Assert.False(result.IsFound);
        Assert.Null(result.ExternalCommentId);
    }

    private static FacebookPagePublishingSettings CreateSettings()
    {
        return new FacebookPagePublishingSettings
        {
            Enabled = true,
            ApiVersion = "v24.0",
            PageId = "123",
            PageAccessToken = "secret-page-token",
            PageUrl = "https://www.facebook.com/amusementparksfun",
            RequestTimeoutSeconds = 10,
        };
    }








}
