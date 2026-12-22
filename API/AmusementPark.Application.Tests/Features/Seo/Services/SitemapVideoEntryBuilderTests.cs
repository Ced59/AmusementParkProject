using AmusementPark.Application.Features.Seo.Models;
using AmusementPark.Application.Features.Seo.Services;
using AmusementPark.Core.Domain.Videos;
using AmusementPark.Core.Localization;
using Xunit;

namespace AmusementPark.Application.Tests.Features.Seo.Services;

public sealed class SitemapVideoEntryBuilderTests
{
    [Fact]
    public void Build_WhenVideoHasAllRequiredDataInLanguage_ShouldBuildEntryFromRealData()
    {
        Video video = CreateEligibleVideo();
        video.Titles = new List<LocalizedText> { new LocalizedText("fr", "  Le grand huit en caméra embarquée  ") };
        video.Descriptions = new List<LocalizedText> { new LocalizedText("fr", "  Vue embarquée complète du grand huit.  ") };
        video.Duration = TimeSpan.FromSeconds(95.4);
        video.PublishedAtUtc = new DateTime(2026, 5, 4, 12, 30, 0, DateTimeKind.Utc);

        SitemapVideoEntry? entry = SitemapVideoEntryBuilder.Build(video, "fr");

        Assert.NotNull(entry);
        Assert.Equal("/api/images/binary/thumb-1", entry!.ThumbnailLocation);
        Assert.Equal("Le grand huit en caméra embarquée", entry.Title);
        Assert.Equal("Vue embarquée complète du grand huit.", entry.Description);
        Assert.Equal("https://www.youtube.com/embed/abcdefghijk", entry.PlayerLocation);
        Assert.Null(entry.ContentLocation);
        Assert.Equal(95, entry.DurationSeconds);
        Assert.Equal(new DateTime(2026, 5, 4, 12, 30, 0, DateTimeKind.Utc), entry.PublicationDateUtc);
    }

    [Fact]
    public void Build_WhenDescriptionMissingInLanguage_ShouldReturnNull()
    {
        Video video = CreateEligibleVideo();
        video.Descriptions = new List<LocalizedText> { new LocalizedText("en", "English only description") };

        SitemapVideoEntry? entry = SitemapVideoEntryBuilder.Build(video, "fr");

        Assert.Null(entry);
    }

    [Fact]
    public void Build_WhenOnlyPlainDescriptionExists_ShouldReturnNull()
    {
        Video video = CreateEligibleVideo();
        video.Description = "Description non localisée";
        video.Descriptions = new List<LocalizedText>();

        SitemapVideoEntry? entry = SitemapVideoEntryBuilder.Build(video, "fr");

        Assert.Null(entry);
    }

    [Fact]
    public void Build_WhenNoThumbnailExists_ShouldReturnNull()
    {
        Video video = CreateEligibleVideo();
        video.ThumbnailImageId = null;
        video.ThumbnailUrl = null;

        SitemapVideoEntry? entry = SitemapVideoEntryBuilder.Build(video, "fr");

        Assert.Null(entry);
    }

    [Fact]
    public void Build_WhenOnlyProviderThumbnailUrlExists_ShouldUseItAsThumbnailLocation()
    {
        Video video = CreateEligibleVideo();
        video.ThumbnailImageId = null;
        video.ThumbnailUrl = "https://i.ytimg.com/vi/abcdefghijk/hqdefault.jpg";

        SitemapVideoEntry? entry = SitemapVideoEntryBuilder.Build(video, "fr");

        Assert.NotNull(entry);
        Assert.Equal("https://i.ytimg.com/vi/abcdefghijk/hqdefault.jpg", entry!.ThumbnailLocation);
    }

    [Fact]
    public void Build_WhenThumbnailUrlIsNotAbsoluteHttp_ShouldReturnNull()
    {
        Video video = CreateEligibleVideo();
        video.ThumbnailImageId = null;
        video.ThumbnailUrl = "thumbnails/relative.jpg";

        SitemapVideoEntry? entry = SitemapVideoEntryBuilder.Build(video, "fr");

        Assert.Null(entry);
    }

    [Fact]
    public void Build_WhenNoPlayableLocationExists_ShouldReturnNull()
    {
        Video video = CreateEligibleVideo();
        video.EmbedUrl = null;
        video.CanonicalUrl = string.Empty;
        video.OriginalUrl = string.Empty;

        SitemapVideoEntry? entry = SitemapVideoEntryBuilder.Build(video, "fr");

        Assert.Null(entry);
    }

    [Fact]
    public void Build_WhenOnlyOriginalUrlExists_ShouldUseItAsContentLocation()
    {
        Video video = CreateEligibleVideo();
        video.EmbedUrl = null;
        video.CanonicalUrl = string.Empty;
        video.OriginalUrl = "https://cdn.example.com/videos/front-row-ride.mp4";

        SitemapVideoEntry? entry = SitemapVideoEntryBuilder.Build(video, "fr");

        Assert.NotNull(entry);
        Assert.Null(entry!.PlayerLocation);
        Assert.Equal("https://cdn.example.com/videos/front-row-ride.mp4", entry.ContentLocation);
    }

    [Fact]
    public void Build_WhenCanonicalUrlIsMediaFile_ShouldUseItAsContentLocation()
    {
        Video video = CreateEligibleVideo();
        video.CanonicalUrl = "https://cdn.example.com/videos/front-row-ride.webm";

        SitemapVideoEntry? entry = SitemapVideoEntryBuilder.Build(video, "fr");

        Assert.NotNull(entry);
        Assert.Equal("https://www.youtube.com/embed/abcdefghijk", entry!.PlayerLocation);
        Assert.Equal("https://cdn.example.com/videos/front-row-ride.webm", entry.ContentLocation);
    }

    [Fact]
    public void Build_WhenOnlyProviderWatchPageUrlsExist_ShouldReturnNull()
    {
        Video video = CreateEligibleVideo();
        video.EmbedUrl = null;

        SitemapVideoEntry? entry = SitemapVideoEntryBuilder.Build(video, "fr");

        Assert.Null(entry);
    }

    [Fact]
    public void Build_WhenTitleEndsWithSupplementaryCharacterAtLimit_ShouldNotSplitSurrogatePair()
    {
        Video video = CreateEligibleVideo();
        video.Titles = new List<LocalizedText> { new LocalizedText("fr", new string('a', 99) + "\U0001F600" + "extra") };
        video.Descriptions = new List<LocalizedText> { new LocalizedText("fr", "Vue embarquée complète du grand huit.") };

        SitemapVideoEntry? entry = SitemapVideoEntryBuilder.Build(video, "fr");

        Assert.NotNull(entry);
        Assert.Equal(new string('a', 99), entry!.Title);
    }

    [Fact]
    public void Build_WhenDescriptionEndsWithSupplementaryCharacterAtLimit_ShouldNotSplitSurrogatePair()
    {
        Video video = CreateEligibleVideo();
        video.Descriptions = new List<LocalizedText> { new LocalizedText("fr", new string('b', 2047) + "\U0001F600" + "extra") };

        SitemapVideoEntry? entry = SitemapVideoEntryBuilder.Build(video, "fr");

        Assert.NotNull(entry);
        Assert.Equal(new string('b', 2047), entry!.Description);
    }

    [Fact]
    public void Build_WhenVideoIsNotPublished_ShouldReturnNull()
    {
        Video video = CreateEligibleVideo();
        video.IsPublished = false;

        SitemapVideoEntry? entry = SitemapVideoEntryBuilder.Build(video, "fr");

        Assert.Null(entry);
    }

    [Fact]
    public void Build_WhenLocalizedTitleMissing_ShouldFallbackToMainTitle()
    {
        Video video = CreateEligibleVideo();
        video.Titles = new List<LocalizedText> { new LocalizedText("en", "English title") };

        SitemapVideoEntry? entry = SitemapVideoEntryBuilder.Build(video, "fr");

        Assert.NotNull(entry);
        Assert.Equal("Front Row Ride", entry!.Title);
    }

    [Fact]
    public void Build_WhenTextsExceedGoogleLimits_ShouldTruncateThem()
    {
        Video video = CreateEligibleVideo();
        video.Titles = new List<LocalizedText> { new LocalizedText("fr", new string('a', 150)) };
        video.Descriptions = new List<LocalizedText> { new LocalizedText("fr", new string('b', 3000)) };

        SitemapVideoEntry? entry = SitemapVideoEntryBuilder.Build(video, "fr");

        Assert.NotNull(entry);
        Assert.Equal(SitemapVideoEntryBuilder.MaxTitleLength, entry!.Title.Length);
        Assert.Equal(SitemapVideoEntryBuilder.MaxDescriptionLength, entry.Description.Length);
    }

    [Fact]
    public void Build_WhenPublicationDateMissing_ShouldFallbackToCreationDate()
    {
        Video video = CreateEligibleVideo();
        video.PublishedAtUtc = null;
        video.CreatedAtUtc = new DateTime(2026, 1, 15, 8, 0, 0, DateTimeKind.Utc);

        SitemapVideoEntry? entry = SitemapVideoEntryBuilder.Build(video, "fr");

        Assert.NotNull(entry);
        Assert.Equal(new DateTime(2026, 1, 15, 8, 0, 0, DateTimeKind.Utc), entry!.PublicationDateUtc);
    }

    private static Video CreateEligibleVideo()
    {
        return new Video
        {
            Id = "video-1",
            OwnerType = VideoOwnerType.Park,
            OwnerId = "park-1",
            Title = "Front Row Ride",
            IsPublished = true,
            ThumbnailImageId = "thumb-1",
            EmbedUrl = "https://www.youtube.com/embed/abcdefghijk",
            CanonicalUrl = "https://www.youtube.com/watch?v=abcdefghijk",
            OriginalUrl = "https://www.youtube.com/watch?v=abcdefghijk",
            Descriptions = new List<LocalizedText> { new LocalizedText("fr", "Vue embarquée complète du grand huit.") },
            UpdatedAtUtc = new DateTime(2026, 3, 1, 0, 0, 0, DateTimeKind.Utc),
        };
    }
}
