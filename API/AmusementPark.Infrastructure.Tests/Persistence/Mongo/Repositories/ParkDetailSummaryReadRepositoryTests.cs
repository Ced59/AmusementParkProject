using AmusementPark.Application.Features.Ratings.Results;
using AmusementPark.Core.Domain.Images;
using AmusementPark.Core.Domain.Parks;
using AmusementPark.Core.Domain.Ratings;
using AmusementPark.Infrastructure.Persistence.Mongo.Documents.Images;
using AmusementPark.Infrastructure.Persistence.Mongo.Repositories;
using Xunit;

namespace AmusementPark.Infrastructure.Tests.Persistence.Mongo.Repositories;

public sealed class ParkDetailSummaryReadRepositoryTests
{
    [Theory]
    [InlineData(ParkStatus.Planned)]
    [InlineData(ParkStatus.UnderConstruction)]
    [InlineData(ParkStatus.Cancelled)]
    public void BuildRatingSummary_WhenParkCannotReceiveRatings_ShouldExcludeRetainedAggregate(ParkStatus status)
    {
        RatingSummaryResult summary = ParkDetailSummaryReadRepository.BuildRatingSummary(
            "park-1",
            status,
            CreateAggregate());

        Assert.Equal(10, summary.RatingCount);
        Assert.Equal(RankingEvidenceLevel.Excluded, summary.Evidence?.Level);
        Assert.False(summary.Evidence?.IsEligibleForMainRanking);
        Assert.Equal(RankingIneligibilityReason.TargetUnavailable, summary.Evidence?.IneligibilityReason);
        Assert.Null(summary.Evidence?.NextThreshold);
    }

    [Fact]
    public void BuildRatingSummary_WhenParkCanReceiveRatings_ShouldEvaluateRetainedAggregate()
    {
        RatingSummaryResult summary = ParkDetailSummaryReadRepository.BuildRatingSummary(
            "park-1",
            ParkStatus.Operating,
            CreateAggregate());

        Assert.Equal(RankingEvidenceLevel.Eligible, summary.Evidence?.Level);
        Assert.True(summary.Evidence?.IsEligibleForMainRanking);
    }

    [Fact]
    public void SelectRepresentativeParkPhoto_PrefersDesignatedCurrentPhotoOverNewerPhoto()
    {
        ImageDocument current = CreateImage("current", ImageCategory.Park, isCurrent: true, isPublished: true, createdAtDay: 1);
        ImageDocument newer = CreateImage("newer", ImageCategory.Park, isCurrent: false, isPublished: true, createdAtDay: 3);

        ImageDocument? selected = ParkDetailSummaryReadRepository.SelectRepresentativeParkPhoto([newer, current]);

        Assert.Equal("current", selected?.Id);
    }

    [Fact]
    public void SelectRepresentativeParkPhoto_WithoutDesignatedPhoto_ChoosesNewestPublishedParkPhoto()
    {
        ImageDocument older = CreateImage("older", ImageCategory.Park, isCurrent: false, isPublished: true, createdAtDay: 1);
        ImageDocument newer = CreateImage("newer", ImageCategory.Park, isCurrent: false, isPublished: true, createdAtDay: 3);
        ImageDocument unpublishedNewest = CreateImage("draft", ImageCategory.Park, isCurrent: true, isPublished: false, createdAtDay: 4);

        ImageDocument? selected = ParkDetailSummaryReadRepository.SelectRepresentativeParkPhoto([older, unpublishedNewest, newer]);

        Assert.Equal("newer", selected?.Id);
    }

    [Fact]
    public void SelectRepresentativeParkPhoto_WithoutPublishedParkPhoto_ReturnsNullForLogoFallback()
    {
        ImageDocument logo = CreateImage("logo", ImageCategory.Logo, isCurrent: true, isPublished: true, createdAtDay: 3);
        ImageDocument unpublished = CreateImage("draft", ImageCategory.Park, isCurrent: false, isPublished: false, createdAtDay: 2);

        ImageDocument? selected = ParkDetailSummaryReadRepository.SelectRepresentativeParkPhoto([logo, unpublished]);

        Assert.Null(selected);
    }

    private static ImageDocument CreateImage(string id, ImageCategory category, bool isCurrent, bool isPublished, int createdAtDay)
    {
        return new ImageDocument
        {
            Id = id,
            Category = category,
            OwnerType = ImageOwnerType.Park,
            OwnerId = "park-1",
            IsCurrent = isCurrent,
            IsPublished = isPublished,
            CreatedAt = new DateTime(2026, 12, createdAtDay, 0, 0, 0, DateTimeKind.Utc),
        };
    }

    private static RatingAggregate CreateAggregate()
    {
        return new RatingAggregate
        {
            TargetType = RatingTargetType.Park,
            TargetId = "park-1",
            ParkId = "park-1",
            RatingCount = 10,
            UniqueContributorCount = 10,
            RatingSum = 45,
            AverageRating = 4.5,
            BayesianScore = 4,
            MutationVersion = 1,
            CalculatedVersion = 1,
            SourceIntegrityIsValid = true,
        };
    }
}
