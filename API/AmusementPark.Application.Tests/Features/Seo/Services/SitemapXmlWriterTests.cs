using System.Xml.Linq;
using AmusementPark.Application.Features.Seo.Models;
using AmusementPark.Application.Features.Seo.Services;
using Xunit;

namespace AmusementPark.Application.Tests.Features.Seo.Services;

public sealed class SitemapXmlWriterTests
{
    [Theory]
    [InlineData(null, "https://amusement-parks.fun")]
    [InlineData("", "https://amusement-parks.fun")]
    [InlineData(" https://example.com/ ", "https://example.com")]
    public void NormalizePublicBaseUrl_WhenValueProvided_ShouldNormalizeOrFallback(string? value, string expected)
    {
        string result = SitemapXmlWriter.NormalizePublicBaseUrl(value!);

        Assert.Equal(expected, result);
    }

    [Fact]
    public void WriteUrlSet_WhenUrlsProvided_ShouldWriteOrderedXmlWithNormalizedValues()
    {
        SitemapXmlWriter writer = new SitemapXmlWriter();
        SitemapUrlEntry[] urls = new[]
        {
            new SitemapUrlEntry("fr/b", new DateTime(2026, 6, 6, 12, 0, 0, DateTimeKind.Local), " Weekly ", 1.5m),
            new SitemapUrlEntry("/fr/a", new DateTime(2026, 1, 2, 0, 0, 0, DateTimeKind.Utc), "Daily", -1m),
        };

        string xml = writer.WriteUrlSet("https://example.com/", urls);
        XDocument document = XDocument.Parse(xml);
        XNamespace ns = "http://www.sitemaps.org/schemas/sitemap/0.9";
        List<XElement> urlElements = document.Root!.Elements(ns + "url").ToList();

        Assert.Equal("urlset", document.Root.Name.LocalName);
        Assert.Equal("https://example.com/fr/a", urlElements[0].Element(ns + "loc")!.Value);
        Assert.Equal("0.0", urlElements[0].Element(ns + "priority")!.Value);
        Assert.Equal("https://example.com/fr/b", urlElements[1].Element(ns + "loc")!.Value);
        Assert.Equal("weekly", urlElements[1].Element(ns + "changefreq")!.Value);
        Assert.Equal("1.0", urlElements[1].Element(ns + "priority")!.Value);
    }

    [Fact]
    public void WriteUrlSet_WhenUrlHasImages_ShouldWriteImageExtensionWithDeclaredNamespace()
    {
        SitemapXmlWriter writer = new SitemapXmlWriter();
        SitemapUrlEntry[] urls = new[]
        {
            new SitemapUrlEntry("/fr/park/park-1/parc", new DateTime(2026, 1, 2, 0, 0, 0, DateTimeKind.Utc), "weekly", 0.85m)
            {
                Images = new[]
                {
                    new SitemapImageEntry("/api/images/binary/image-1", "Légende & <parc>", "Titre", 50.2752168, 3.2889168),
                    new SitemapImageEntry("/api/images/binary/image-2"),
                },
            },
            new SitemapUrlEntry("/fr/home"),
        };

        string xml = writer.WriteUrlSet("https://example.com/", urls);
        XDocument document = XDocument.Parse(xml);
        XNamespace ns = "http://www.sitemaps.org/schemas/sitemap/0.9";
        XNamespace imageNs = "http://www.google.com/schemas/sitemap-image/1.1";

        Assert.Contains("xmlns:image=\"http://www.google.com/schemas/sitemap-image/1.1\"", xml, StringComparison.Ordinal);
        XElement parkUrl = document.Root!.Elements(ns + "url").Single(element => element.Element(ns + "loc")!.Value.EndsWith("/parc", StringComparison.Ordinal));
        List<XElement> imageElements = parkUrl.Elements(imageNs + "image").ToList();
        Assert.Equal(2, imageElements.Count);
        Assert.Equal("https://example.com/api/images/binary/image-1", imageElements[0].Element(imageNs + "loc")!.Value);
        Assert.Equal("Légende & <parc>", imageElements[0].Element(imageNs + "caption")!.Value);
        Assert.Equal("50.275217, 3.288917", imageElements[0].Element(imageNs + "geo_location")!.Value);
        Assert.Equal("Titre", imageElements[0].Element(imageNs + "title")!.Value);
        Assert.Equal("https://example.com/api/images/binary/image-2", imageElements[1].Element(imageNs + "loc")!.Value);
        Assert.Null(imageElements[1].Element(imageNs + "caption"));
        Assert.Null(imageElements[1].Element(imageNs + "geo_location"));
        Assert.Null(imageElements[1].Element(imageNs + "title"));
        XElement homeUrl = document.Root.Elements(ns + "url").Single(element => element.Element(ns + "loc")!.Value.EndsWith("/home", StringComparison.Ordinal));
        Assert.Empty(homeUrl.Elements(imageNs + "image"));
    }

    [Fact]
    public void WriteUrlSet_WhenUrlHasVideos_ShouldWriteVideoExtensionWithDeclaredNamespace()
    {
        SitemapXmlWriter writer = new SitemapXmlWriter();
        SitemapUrlEntry[] urls = new[]
        {
            new SitemapUrlEntry("/fr/park/park-1/visible-park/videos/video-1/front-row-ride", new DateTime(2026, 3, 1, 0, 0, 0, DateTimeKind.Utc), "weekly", 0.66m)
            {
                Videos = new[]
                {
                    new SitemapVideoEntry(
                        "/api/images/binary/thumb-1",
                        "Le grand huit en caméra embarquée",
                        "Vue embarquée complète & intégrale",
                        "https://www.youtube.com/embed/abcdefghijk",
                        "https://www.youtube.com/watch?v=abcdefghijk",
                        95,
                        new DateTime(2026, 5, 4, 12, 30, 0, DateTimeKind.Utc)),
                    new SitemapVideoEntry(
                        "https://i.ytimg.com/vi/abcdefghijk/hqdefault.jpg",
                        "Titre simple",
                        "Description simple",
                        null,
                        "https://www.youtube.com/watch?v=abcdefghijk"),
                },
            },
            new SitemapUrlEntry("/fr/home"),
        };

        string xml = writer.WriteUrlSet("https://example.com/", urls);
        XDocument document = XDocument.Parse(xml);
        XNamespace ns = "http://www.sitemaps.org/schemas/sitemap/0.9";
        XNamespace videoNs = "http://www.google.com/schemas/sitemap-video/1.1";

        Assert.Contains("xmlns:video=\"http://www.google.com/schemas/sitemap-video/1.1\"", xml, StringComparison.Ordinal);
        XElement watchUrl = document.Root!.Elements(ns + "url").Single(element => element.Element(ns + "loc")!.Value.EndsWith("/front-row-ride", StringComparison.Ordinal));
        List<XElement> videoElements = watchUrl.Elements(videoNs + "video").ToList();
        Assert.Equal(2, videoElements.Count);
        Assert.Equal("https://example.com/api/images/binary/thumb-1", videoElements[0].Element(videoNs + "thumbnail_loc")!.Value);
        Assert.Equal("Le grand huit en caméra embarquée", videoElements[0].Element(videoNs + "title")!.Value);
        Assert.Equal("Vue embarquée complète & intégrale", videoElements[0].Element(videoNs + "description")!.Value);
        Assert.Equal("https://www.youtube.com/embed/abcdefghijk", videoElements[0].Element(videoNs + "player_loc")!.Value);
        Assert.Equal("https://www.youtube.com/watch?v=abcdefghijk", videoElements[0].Element(videoNs + "content_loc")!.Value);
        Assert.Equal("95", videoElements[0].Element(videoNs + "duration")!.Value);
        Assert.Equal("2026-05-04T12:30:00+00:00", videoElements[0].Element(videoNs + "publication_date")!.Value);
        Assert.Equal("https://i.ytimg.com/vi/abcdefghijk/hqdefault.jpg", videoElements[1].Element(videoNs + "thumbnail_loc")!.Value);
        Assert.Null(videoElements[1].Element(videoNs + "player_loc"));
        Assert.Null(videoElements[1].Element(videoNs + "duration"));
        Assert.Null(videoElements[1].Element(videoNs + "publication_date"));
        XElement homeUrl = document.Root.Elements(ns + "url").Single(element => element.Element(ns + "loc")!.Value.EndsWith("/home", StringComparison.Ordinal));
        Assert.Empty(homeUrl.Elements(videoNs + "video"));
    }

    [Fact]
    public void WriteUrlSet_WhenNoUrlHasVideos_ShouldNotDeclareVideoNamespace()
    {
        SitemapXmlWriter writer = new SitemapXmlWriter();
        SitemapUrlEntry[] urls = new[] { new SitemapUrlEntry("/fr/home") };

        string xml = writer.WriteUrlSet("https://example.com", urls);

        Assert.DoesNotContain("sitemap-video", xml, StringComparison.Ordinal);
    }

    [Fact]
    public void WriteUrlSet_WhenNoUrlHasImages_ShouldNotDeclareImageNamespace()
    {
        SitemapXmlWriter writer = new SitemapXmlWriter();
        SitemapUrlEntry[] urls = new[] { new SitemapUrlEntry("/fr/home") };

        string xml = writer.WriteUrlSet("https://example.com", urls);

        Assert.DoesNotContain("sitemap-image", xml, StringComparison.Ordinal);
    }

    [Fact]
    public void WriteSitemapIndex_WhenSectionsProvided_ShouldWriteSitemapLocations()
    {
        SitemapXmlWriter writer = new SitemapXmlWriter();
        SitemapSectionStats[] sections = new[]
        {
            new SitemapSectionStats("static", "static.xml", "Static", 2, new DateTime(2026, 6, 6, 0, 0, 0, DateTimeKind.Utc)),
            new SitemapSectionStats("parks", "parks.xml", "Parks", 3, null),
        };

        string xml = writer.WriteSitemapIndex("https://example.com/", sections);
        XDocument document = XDocument.Parse(xml);
        XNamespace ns = "http://www.sitemaps.org/schemas/sitemap/0.9";
        List<XElement> sitemapElements = document.Root!.Elements(ns + "sitemap").ToList();

        Assert.Equal("sitemapindex", document.Root.Name.LocalName);
        Assert.Equal("https://example.com/static.xml", sitemapElements[0].Element(ns + "loc")!.Value);
        Assert.Equal("2026-06-06", sitemapElements[0].Element(ns + "lastmod")!.Value);
        Assert.Equal("https://example.com/parks.xml", sitemapElements[1].Element(ns + "loc")!.Value);
        Assert.Null(sitemapElements[1].Element(ns + "lastmod"));
    }
}
