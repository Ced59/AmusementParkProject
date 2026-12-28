using System.Globalization;
using System.Text;
using System.Xml;
using AmusementPark.Application.Features.Seo.Models;
using AmusementPark.Application.Features.Seo.Ports;

namespace AmusementPark.Application.Features.Seo.Services;

/// <summary>
/// Écriture XML stricte des sitemaps et sitemap index.
/// </summary>
public sealed class SitemapXmlWriter : ISitemapXmlWriter
{
    internal const string SitemapNamespace = "http://www.sitemaps.org/schemas/sitemap/0.9";

    internal const string ImageNamespace = "http://www.google.com/schemas/sitemap-image/1.1";

    internal const string VideoNamespace = "http://www.google.com/schemas/sitemap-video/1.1";

    internal const string NewsNamespace = "http://www.google.com/schemas/sitemap-news/0.9";

    public string WriteUrlSet(string publicBaseUrl, IReadOnlyCollection<SitemapUrlEntry> urls)
    {
        string normalizedBaseUrl = NormalizePublicBaseUrl(publicBaseUrl);
        bool hasImages = urls.Any(static url => url.Images.Count > 0);
        bool hasVideos = urls.Any(static url => url.Videos.Count > 0);
        bool hasNews = urls.Any(static url => url.News is not null);
        XmlWriterSettings settings = CreateSettings();
        using StringWriterWithEncoding stringWriter = new StringWriterWithEncoding(Encoding.UTF8);
        using (XmlWriter writer = XmlWriter.Create(stringWriter, settings))
        {
            writer.WriteStartDocument();
            writer.WriteStartElement("urlset", SitemapNamespace);
            if (hasImages)
            {
                writer.WriteAttributeString("xmlns", "image", null, ImageNamespace);
            }

            if (hasVideos)
            {
                writer.WriteAttributeString("xmlns", "video", null, VideoNamespace);
            }

            if (hasNews)
            {
                writer.WriteAttributeString("xmlns", "news", null, NewsNamespace);
            }

            foreach (SitemapUrlEntry url in urls.OrderBy(static value => value.RelativePath, StringComparer.OrdinalIgnoreCase))
            {
                writer.WriteStartElement("url");
                writer.WriteElementString("loc", $"{normalizedBaseUrl}{NormalizeRelativePath(url.RelativePath)}");

                if (url.LastModifiedUtc.HasValue)
                {
                    writer.WriteElementString("lastmod", url.LastModifiedUtc.Value.ToUniversalTime().ToString("yyyy-MM-dd", CultureInfo.InvariantCulture));
                }

                if (!string.IsNullOrWhiteSpace(url.ChangeFrequency))
                {
                    writer.WriteElementString("changefreq", url.ChangeFrequency.Trim().ToLowerInvariant());
                }

                if (url.Priority.HasValue)
                {
                    decimal priority = Math.Clamp(url.Priority.Value, 0m, 1m);
                    writer.WriteElementString("priority", priority.ToString("0.0", CultureInfo.InvariantCulture));
                }

                if (url.News is not null)
                {
                    WriteNewsEntry(writer, url.News);
                }

                foreach (SitemapImageEntry image in url.Images)
                {
                    WriteImageEntry(writer, normalizedBaseUrl, image);
                }

                foreach (SitemapVideoEntry video in url.Videos)
                {
                    WriteVideoEntry(writer, normalizedBaseUrl, video);
                }

                writer.WriteEndElement();
            }

            writer.WriteEndElement();
            writer.WriteEndDocument();
        }

        return stringWriter.ToString();
    }

    private static void WriteNewsEntry(XmlWriter writer, SitemapNewsEntry news)
    {
        writer.WriteStartElement("news", "news", NewsNamespace);
        writer.WriteStartElement("news", "publication", NewsNamespace);
        writer.WriteElementString("news", "name", NewsNamespace, news.PublicationName.Trim());
        writer.WriteElementString("news", "language", NewsNamespace, news.Language.Trim().ToLowerInvariant());
        writer.WriteEndElement();
        writer.WriteElementString("news", "publication_date", NewsNamespace, news.PublicationDateUtc.ToUniversalTime().ToString("yyyy-MM-dd'T'HH:mm:ss'Z'", CultureInfo.InvariantCulture));
        writer.WriteElementString("news", "title", NewsNamespace, news.Title.Trim());
        writer.WriteEndElement();
    }

    private static void WriteImageEntry(XmlWriter writer, string normalizedBaseUrl, SitemapImageEntry image)
    {
        writer.WriteStartElement("image", "image", ImageNamespace);
        writer.WriteElementString("image", "loc", ImageNamespace, $"{normalizedBaseUrl}{NormalizeRelativePath(image.RelativePath)}");

        if (!string.IsNullOrWhiteSpace(image.Caption))
        {
            writer.WriteElementString("image", "caption", ImageNamespace, image.Caption.Trim());
        }

        if (image.Latitude.HasValue && image.Longitude.HasValue)
        {
            string geoLocation = string.Create(
                CultureInfo.InvariantCulture,
                $"{image.Latitude.Value:0.######}, {image.Longitude.Value:0.######}");
            writer.WriteElementString("image", "geo_location", ImageNamespace, geoLocation);
        }

        if (!string.IsNullOrWhiteSpace(image.Title))
        {
            writer.WriteElementString("image", "title", ImageNamespace, image.Title.Trim());
        }

        writer.WriteEndElement();
    }

    private static void WriteVideoEntry(XmlWriter writer, string normalizedBaseUrl, SitemapVideoEntry video)
    {
        writer.WriteStartElement("video", "video", VideoNamespace);
        writer.WriteElementString("video", "thumbnail_loc", VideoNamespace, ResolveLocation(normalizedBaseUrl, video.ThumbnailLocation));
        writer.WriteElementString("video", "title", VideoNamespace, video.Title.Trim());
        writer.WriteElementString("video", "description", VideoNamespace, video.Description.Trim());

        if (!string.IsNullOrWhiteSpace(video.PlayerLocation))
        {
            writer.WriteElementString("video", "player_loc", VideoNamespace, video.PlayerLocation.Trim());
        }

        if (!string.IsNullOrWhiteSpace(video.ContentLocation))
        {
            writer.WriteElementString("video", "content_loc", VideoNamespace, video.ContentLocation.Trim());
        }

        if (video.DurationSeconds.HasValue && video.DurationSeconds.Value > 0)
        {
            writer.WriteElementString("video", "duration", VideoNamespace, video.DurationSeconds.Value.ToString(CultureInfo.InvariantCulture));
        }

        if (video.PublicationDateUtc.HasValue)
        {
            writer.WriteElementString(
                "video",
                "publication_date",
                VideoNamespace,
                video.PublicationDateUtc.Value.ToUniversalTime().ToString("yyyy-MM-ddTHH:mm:ss+00:00", CultureInfo.InvariantCulture));
        }

        writer.WriteEndElement();
    }

    private static string ResolveLocation(string normalizedBaseUrl, string location)
    {
        string value = location.Trim();
        return value.StartsWith("http://", StringComparison.OrdinalIgnoreCase) ||
               value.StartsWith("https://", StringComparison.OrdinalIgnoreCase)
            ? value
            : $"{normalizedBaseUrl}{NormalizeRelativePath(value)}";
    }

    public string WriteSitemapIndex(string publicBaseUrl, IReadOnlyCollection<SitemapSectionStats> sections)
    {
        string normalizedBaseUrl = NormalizePublicBaseUrl(publicBaseUrl);
        XmlWriterSettings settings = CreateSettings();
        using StringWriterWithEncoding stringWriter = new StringWriterWithEncoding(Encoding.UTF8);
        using (XmlWriter writer = XmlWriter.Create(stringWriter, settings))
        {
            writer.WriteStartDocument();
            writer.WriteStartElement("sitemapindex", "http://www.sitemaps.org/schemas/sitemap/0.9");

            foreach (SitemapSectionStats section in sections)
            {
                writer.WriteStartElement("sitemap");
                writer.WriteElementString("loc", $"{normalizedBaseUrl}/{section.FileName}");

                if (section.LastModifiedUtc.HasValue)
                {
                    writer.WriteElementString("lastmod", section.LastModifiedUtc.Value.ToUniversalTime().ToString("yyyy-MM-dd", CultureInfo.InvariantCulture));
                }

                writer.WriteEndElement();
            }

            writer.WriteEndElement();
            writer.WriteEndDocument();
        }

        return stringWriter.ToString();
    }

    public static string NormalizePublicBaseUrl(string publicBaseUrl)
    {
        if (string.IsNullOrWhiteSpace(publicBaseUrl))
        {
            return "https://amusement-parks.fun";
        }

        return publicBaseUrl.Trim().TrimEnd('/');
    }

    private static string NormalizeRelativePath(string relativePath)
    {
        if (string.IsNullOrWhiteSpace(relativePath))
        {
            return "/";
        }

        string value = relativePath.Trim();
        return value.StartsWith('/') ? value : $"/{value}";
    }

    private static XmlWriterSettings CreateSettings()
    {
        return new XmlWriterSettings
        {
            Encoding = new UTF8Encoding(encoderShouldEmitUTF8Identifier: false),
            Indent = true,
            OmitXmlDeclaration = false,
        };
    }

}
