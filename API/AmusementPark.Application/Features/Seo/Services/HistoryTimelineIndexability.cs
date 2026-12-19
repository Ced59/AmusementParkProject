using AmusementPark.Core.Domain.History;
using AmusementPark.Core.Domain.Parks;

namespace AmusementPark.Application.Features.Seo.Services;

/// <summary>
/// Langues indexables de chaque chronologie, par proprietaire : une langue
/// n'est presente que si la chronologie y passe le predicat de substance de
/// <see cref="SeoPageValuePolicy.IsHistoryTimelineIndexable"/> (au moins
/// deux evenements et resumes cumules suffisants dans cette langue).
/// </summary>
internal sealed record HistoryTimelineIndexability(
    IReadOnlyDictionary<string, IReadOnlyCollection<string>> ParkLanguagesById,
    IReadOnlyDictionary<string, IReadOnlyCollection<string>> ParkItemLanguagesById,
    IReadOnlyDictionary<string, IReadOnlyCollection<string>> StandaloneAttractionLanguagesById)
{
    public IReadOnlyCollection<string> ResolveParkLanguages(string parkId)
    {
        return this.ParkLanguagesById.GetValueOrDefault(parkId) ?? Array.Empty<string>();
    }

    public IReadOnlyCollection<string> ResolveParkItemLanguages(string parkItemId)
    {
        return this.ParkItemLanguagesById.GetValueOrDefault(parkItemId) ?? Array.Empty<string>();
    }

    public IReadOnlyCollection<string> ResolveStandaloneAttractionLanguages(string standaloneAttractionId)
    {
        return this.StandaloneAttractionLanguagesById.GetValueOrDefault(standaloneAttractionId) ?? Array.Empty<string>();
    }
}
