using AmusementPark.Core.Domain.History;

namespace AmusementPark.Application.Features.History.Results;

public sealed record PublicHistoricalTimelineEntryResult(
    HistoricalFact Fact,
    IReadOnlyCollection<HistoricalSourceReference> Sources,
    HistoryEvent? Narrative = null,
    string? CurrentSubjectName = null,
    bool HasPublishedLineage = false)
{
    // Photo propre à l'entrée de la frise : image principale du récit public
    // quand il en a une, sinon photo principale publiée du sujet courant
    // (élément du parc ou parc lui-même). Null quand aucune photo réelle
    // n'existe pour l'entrée : le front n'affiche alors aucun bloc photo.
    public string? MainImageId { get; init; }
}
