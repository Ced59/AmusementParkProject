namespace AmusementPark.Application.Features.ParkGraphUpserts.Contracts;

public sealed class ParkGraphExportVideoExternalMetadata
{
    public string? Source { get; set; }

    public DateTime? FetchedAtUtc { get; set; }

    public string? ProviderTitle { get; set; }

    public string? ProviderDescription { get; set; }

    public string? ProviderChannelId { get; set; }

    public string? ProviderChannelUrl { get; set; }

    public long? ProviderViewCount { get; set; }
}
