using System.Collections.Generic;
using AmusementPark.WebAPI.Contracts.Common;
using AmusementPark.WebAPI.Contracts.Ratings;

namespace AmusementPark.WebAPI.Contracts.ParkItems;

/// <summary>
/// Contrat HTTP détaillé d'un park item.
/// </summary>
public sealed class ParkItemDto
{
    public string? Id { get; set; }

    public string ParkId { get; set; } = string.Empty;

    public string? ZoneId { get; set; }

    public string Name { get; set; } = string.Empty;

    public ParkItemCategoryDto Category { get; set; }

    public ParkItemTypeDto Type { get; set; }

    public string? Subtype { get; set; }

    public double? Latitude { get; set; }

    public double? Longitude { get; set; }

    public List<LocalizedTextDto> Descriptions { get; set; } = new();

    public AttractionDetailsDto? AttractionDetails { get; set; }

    public AttractionLocationsDto? AttractionLocations { get; set; }

    public bool IsVisible { get; set; } = true;

    /// <summary>
    /// Éligibilité de publication calculée par le domaine
    /// (<c>ParkItem.EvaluateContentQuality().IsPublishable</c>). Le front
    /// consomme ce signal pour le seuil SEO sans recalculer la règle métier.
    /// </summary>
    public bool IsPublishable { get; set; }

    public AdminReviewStatusDto AdminReviewStatus { get; set; } = AdminReviewStatusDto.Validated;

    public RatingSummaryDto? Rating { get; set; }

    public string? MainImageId { get; set; }
}
