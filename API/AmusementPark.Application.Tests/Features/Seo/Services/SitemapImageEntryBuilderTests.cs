using AmusementPark.Application.Features.Seo.Models;
using AmusementPark.Application.Features.Seo.Services;
using AmusementPark.Core.Domain.Images;
using AmusementPark.Core.Geo;
using AmusementPark.Core.Localization;
using Xunit;

namespace AmusementPark.Application.Tests.Features.Seo.Services;

public sealed class SitemapImageEntryBuilderTests
{
    [Fact]
    public void Build_WhenImageHasLocalizedCaptionAndAlt_ShouldUseCaptionAndDistinctTitle()
    {
        Image image = CreateImage("image-1");
        image.Captions = new List<LocalizedText> { new LocalizedText("fr", "  Le grand huit  "), new LocalizedText("en", "The roller coaster") };
        image.AltTexts = new List<LocalizedText> { new LocalizedText("fr", "Vue du grand huit") };

        IReadOnlyCollection<SitemapImageEntry> entries = SitemapImageEntryBuilder.Build(new[] { image }, "fr");

        SitemapImageEntry entry = Assert.Single(entries);
        Assert.Equal("/api/images/binary/image-1", entry.RelativePath);
        Assert.Equal("Le grand huit", entry.Caption);
        Assert.Equal("Vue du grand huit", entry.Title);
    }

    [Fact]
    public void Build_WhenCaptionMissingInLanguage_ShouldFallbackToLocalizedAltAsCaption()
    {
        Image image = CreateImage("image-1");
        image.Captions = new List<LocalizedText> { new LocalizedText("en", "English only caption") };
        image.AltTexts = new List<LocalizedText> { new LocalizedText("fr", "Texte alternatif") };

        IReadOnlyCollection<SitemapImageEntry> entries = SitemapImageEntryBuilder.Build(new[] { image }, "fr");

        SitemapImageEntry entry = Assert.Single(entries);
        Assert.Equal("Texte alternatif", entry.Caption);
        Assert.Null(entry.Title);
    }

    [Fact]
    public void Build_WhenNoLocalizedTextExists_ShouldEmitLocationOnlyWithoutInventedText()
    {
        Image image = CreateImage("image-1");
        image.Description = "20260627_132554.jpg";
        image.OriginalFileName = "20260627_132554.jpg";

        IReadOnlyCollection<SitemapImageEntry> entries = SitemapImageEntryBuilder.Build(new[] { image }, "fr");

        SitemapImageEntry entry = Assert.Single(entries);
        Assert.Equal("/api/images/binary/image-1", entry.RelativePath);
        Assert.Null(entry.Caption);
        Assert.Null(entry.Title);
    }

    [Fact]
    public void Build_WhenAltEqualsCaption_ShouldNotDuplicateItAsTitle()
    {
        Image image = CreateImage("image-1");
        image.Captions = new List<LocalizedText> { new LocalizedText("fr", "Même texte") };
        image.AltTexts = new List<LocalizedText> { new LocalizedText("fr", "Même texte") };

        IReadOnlyCollection<SitemapImageEntry> entries = SitemapImageEntryBuilder.Build(new[] { image }, "fr");

        SitemapImageEntry entry = Assert.Single(entries);
        Assert.Equal("Même texte", entry.Caption);
        Assert.Null(entry.Title);
    }

    [Fact]
    public void Build_WhenImageHasRealGeoLocation_ShouldExposeIt()
    {
        Image image = CreateImage("image-1");
        image.GeoLocation = new GeoPoint(50.2752168, 3.2889168);

        IReadOnlyCollection<SitemapImageEntry> entries = SitemapImageEntryBuilder.Build(new[] { image }, "fr");

        SitemapImageEntry entry = Assert.Single(entries);
        Assert.Equal(50.2752168, entry.Latitude);
        Assert.Equal(3.2889168, entry.Longitude);
    }

    [Fact]
    public void Build_WhenImageHasSentinelZeroGeoLocation_ShouldNotExposeIt()
    {
        Image image = CreateImage("image-1");
        image.GeoLocation = new GeoPoint(0d, 0d);

        IReadOnlyCollection<SitemapImageEntry> entries = SitemapImageEntryBuilder.Build(new[] { image }, "fr");

        SitemapImageEntry entry = Assert.Single(entries);
        Assert.Null(entry.Latitude);
        Assert.Null(entry.Longitude);
    }

    [Fact]
    public void Build_WhenImagesAreUnpublishedOrDuplicated_ShouldSkipThem()
    {
        Image published = CreateImage("image-1");
        Image duplicate = CreateImage("image-1");
        Image unpublished = CreateImage("image-2");
        unpublished.IsPublished = false;
        Image withoutId = CreateImage(" ");

        IReadOnlyCollection<SitemapImageEntry> entries = SitemapImageEntryBuilder.Build(
            new[] { published, duplicate, unpublished, withoutId },
            "fr");

        SitemapImageEntry entry = Assert.Single(entries);
        Assert.Equal("/api/images/binary/image-1", entry.RelativePath);
    }

    [Fact]
    public void Build_WhenLanguageCodeHasRegion_ShouldMatchByTwoLetterPrefix()
    {
        Image image = CreateImage("image-1");
        image.Captions = new List<LocalizedText> { new LocalizedText("fr-FR", "Légende régionale") };

        IReadOnlyCollection<SitemapImageEntry> entries = SitemapImageEntryBuilder.Build(new[] { image }, "fr");

        SitemapImageEntry entry = Assert.Single(entries);
        Assert.Equal("Légende régionale", entry.Caption);
    }

    private static Image CreateImage(string id)
    {
        return new Image
        {
            Id = id,
            OwnerType = ImageOwnerType.Park,
            OwnerId = "park-1",
            Category = ImageCategory.Park,
            IsPublished = true,
        };
    }
}
