using AmusementPark.Core.Localization;

namespace AmusementPark.Application.Features.ParkGraphUpserts.Contracts;

public sealed class ParkGraphExportVideo
{
    public string VideoId { get; set; } = string.Empty;

    public string Id { get; set; } = string.Empty;

    public string OwnerType { get; set; } = string.Empty;

    public string OwnerId { get; set; } = string.Empty;

    public string? OwnerKey { get; set; }

    public string Type { get; set; } = string.Empty;

    public string HostingProvider { get; set; } = string.Empty;

    public string OriginalUrl { get; set; } = string.Empty;

    public string? CanonicalUrl { get; set; }

    public string? EmbedUrl { get; set; }

    public string? ExternalId { get; set; }

    public string? Title { get; set; }

    public string? Description { get; set; }

    public List<LocalizedText> Titles { get; set; } = new List<LocalizedText>();

    public List<LocalizedText> Descriptions { get; set; } = new List<LocalizedText>();

    public string? CreatorName { get; set; }

    public string? CreatorUrl { get; set; }

    public string? ThumbnailUrl { get; set; }

    public string? ThumbnailImageId { get; set; }

    public long? DurationSeconds { get; set; }

    public DateTime? PublishedAtUtc { get; set; }

    public List<string> LanguageCodes { get; set; } = new List<string>();

    public List<string> TagIds { get; set; } = new List<string>();

    public bool IsPublished { get; set; }

    public ParkGraphExportVideoExternalMetadata ExternalMetadata { get; set; } = new ParkGraphExportVideoExternalMetadata();
}
