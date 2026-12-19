using AmusementPark.Application.Features.Comments.Results;
using AmusementPark.Core.Domain.Comments;
using AmusementPark.Core.Domain.Users;
using AmusementPark.Core.Localization;
using AmusementPark.WebAPI.Contracts.Comments;
using AmusementPark.WebAPI.Mappers;
using Xunit;

namespace AmusementPark.WebAPI.Tests.Mappers;

public sealed class CommentsHttpMappersTests
{
    [Theory]
    [InlineData(null, false, false)]
    [InlineData("another-user", false, false)]
    [InlineData("author-1", false, true)]
    [InlineData("another-user", true, true)]
    public void ToHttp_ShouldExposeOnlyTheCurrentActorsManagementRights(
        string? actorUserId,
        bool canManageAll,
        bool expected)
    {
        CommentResult result = new CommentResult(
            "comment-1",
            CommentTargetType.Park,
            "park-1",
            "author-1",
            "Alice",
            "/images/avatar-1",
            Role.Moderator,
            new[] { new LocalizedText("fr", "<p>Avis</p>") },
            false,
            new DateTime(2026, 7, 1, 10, 0, 0, DateTimeKind.Utc),
            new DateTime(2026, 7, 1, 10, 0, 0, DateTimeKind.Utc),
            7);

        CommentDto dto = result.ToHttp(actorUserId, canManageAll);

        Assert.Equal(expected, dto.CanUpdate);
        Assert.Equal(expected, dto.CanDelete);
        Assert.Equal("/images/avatar-1", dto.AuthorAvatarUrl);
        Assert.Equal(7, dto.Revision);
    }

    [Fact]
    public void ThreadToHttp_ShouldExposeTargetImageId()
    {
        CommentThreadResult result = new CommentThreadResult(
            CommentTargetType.ParkItem,
            "item-1",
            "Attraction témoin",
            "park-1",
            "Parc témoin",
            Array.Empty<CommentResult>())
        {
            TargetImageId = "image-item-main",
        };

        CommentThreadDto dto = result.ToHttp();

        Assert.Equal("image-item-main", dto.TargetImageId);
        Assert.Equal("ParkItem", dto.TargetType);
        Assert.Equal("item-1", dto.TargetId);
    }

    [Fact]
    public void ToApplication_ShouldMapExpectedRevision()
    {
        UpdateCommentRequestDto request = new UpdateCommentRequestDto
        {
            Revision = 7,
        };

        AmusementPark.Application.Features.Comments.Contracts.CommentEditModel result =
            request.ToApplication();

        Assert.Equal(7, result.ExpectedRevision);
    }

    [Fact]
    public void SummaryToHttp_ShouldExposeTotalAndLanguageCounts()
    {
        CommentSummaryResult result = new CommentSummaryResult(
            CommentTargetType.ParkItem,
            "item-1",
            7,
            "fr",
            3,
            null);

        CommentSummaryDto dto = result.ToHttp();

        Assert.Equal(7, dto.CommentCount);
        Assert.Equal("fr", dto.LanguageCode);
        Assert.Equal(3, dto.LanguageCommentCount);
    }
}
