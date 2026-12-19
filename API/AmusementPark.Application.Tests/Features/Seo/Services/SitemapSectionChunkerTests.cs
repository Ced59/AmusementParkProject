using System.Xml.Linq;
using AmusementPark.Application.Features.Seo.Models;
using AmusementPark.Application.Features.Seo.Services;
using Xunit;

namespace AmusementPark.Application.Tests.Features.Seo.Services;

public sealed class SitemapSectionChunkerTests
{
    [Fact]
    public void BuildChunkXml_WhenSectionContainsImages_ShouldKeepImageExtensionAndNamespace()
    {
        SitemapXmlWriter writer = new SitemapXmlWriter();
        List<SitemapUrlEntry> urls = new List<SitemapUrlEntry>();
        for (int index = 1; index <= SitemapSectionChunker.MaxUrlsPerPublicSitemapFile + 1; index++)
        {
            urls.Add(new SitemapUrlEntry($"/fr/park/park-{index}/parc-{index}"));
        }

        urls[0] = new SitemapUrlEntry("/fr/park/park-1/parc-1")
        {
            Images = new[] { new SitemapImageEntry("/api/images/binary/image-1", "Légende") },
        };
        string sectionXml = writer.WriteUrlSet("https://example.com", urls);

        string firstChunkXml = SitemapSectionChunker.BuildChunkXml(sectionXml, 1);
        string secondChunkXml = SitemapSectionChunker.BuildChunkXml(sectionXml, 2);

        XNamespace ns = "http://www.sitemaps.org/schemas/sitemap/0.9";
        XNamespace imageNs = "http://www.google.com/schemas/sitemap-image/1.1";
        XDocument firstChunk = XDocument.Parse(firstChunkXml);
        Assert.Contains("xmlns:image=\"http://www.google.com/schemas/sitemap-image/1.1\"", firstChunkXml, StringComparison.Ordinal);
        XElement firstUrl = firstChunk.Root!.Elements(ns + "url").First();
        XElement image = Assert.Single(firstUrl.Elements(imageNs + "image"));
        Assert.Equal("https://example.com/api/images/binary/image-1", image.Element(imageNs + "loc")!.Value);
        Assert.Equal("Légende", image.Element(imageNs + "caption")!.Value);

        XDocument secondChunk = XDocument.Parse(secondChunkXml);
        Assert.Single(secondChunk.Root!.Elements(ns + "url"));
        Assert.DoesNotContain("sitemap-image", secondChunkXml, StringComparison.Ordinal);
    }
}
