using AmusementPark.Core.Domain.Images;
using AmusementPark.Core.Domain.News;
using AmusementPark.Core.Domain.Parks;

namespace AmusementPark.Application.Features.News.Results;

/// <summary>
/// Article d'actualité hydraté avec ses liaisons optionnelles résolues.
/// </summary>
public sealed class NewsArticleResult
{
    public required NewsArticle Article { get; init; }

    public Image? HeroImage { get; init; }

    public IReadOnlyCollection<Park> LinkedParks { get; init; } = Array.Empty<Park>();

    public IReadOnlyCollection<ParkItem> LinkedParkItems { get; init; } = Array.Empty<ParkItem>();
}
