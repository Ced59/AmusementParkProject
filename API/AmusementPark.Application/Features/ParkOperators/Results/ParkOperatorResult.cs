using AmusementPark.Core.Domain.Parks;
using AmusementPark.Core.Localization;

namespace AmusementPark.Application.Features.ParkOperators.Results;

/// <summary>
/// Résultat applicatif de lecture d'un exploitant de parcs, enrichi du
/// nombre de parcs publics rattachés (consommé par le front pour appliquer
/// le prédicat SEO partagé des références).
/// </summary>
public sealed class ParkOperatorResult
{
    /// <summary>
    /// Identifiant de l'exploitant.
    /// </summary>
    public string? Id { get; init; }

    /// <summary>
    /// Nom de l'exploitant.
    /// </summary>
    public string Name { get; init; } = string.Empty;

    /// <summary>
    /// Nom légal ou complet, si différent du nom d'affichage.
    /// </summary>
    public string? LegalName { get; init; }

    /// <summary>
    /// Année de création.
    /// </summary>
    public int? FoundedYear { get; init; }

    /// <summary>
    /// Année de fin d'activité éventuelle.
    /// </summary>
    public int? ClosedYear { get; init; }

    /// <summary>
    /// Coordonnées facultatives.
    /// </summary>
    public ParkReferenceContactDetails? ContactDetails { get; init; }

    /// <summary>
    /// Description localisée.
    /// </summary>
    public IReadOnlyCollection<LocalizedText> Description { get; init; } = Array.Empty<LocalizedText>();

    /// <summary>
    /// Statut de revue interne back-office.
    /// </summary>
    public AdminReviewStatus AdminReviewStatus { get; init; }

    /// <summary>
    /// Nombre de parcs publiquement découvrables rattachés à l'exploitant.
    /// </summary>
    public int ParkCount { get; init; }

    /// <summary>
    /// Construit le résultat à partir de l'entité et du compteur de parcs publics.
    /// </summary>
    public static ParkOperatorResult FromEntity(ParkOperator entity, int parkCount)
    {
        ArgumentNullException.ThrowIfNull(entity);
        return new ParkOperatorResult
        {
            Id = entity.Id,
            Name = entity.Name,
            LegalName = entity.LegalName,
            FoundedYear = entity.FoundedYear,
            ClosedYear = entity.ClosedYear,
            ContactDetails = entity.ContactDetails,
            Description = entity.Description,
            AdminReviewStatus = entity.AdminReviewStatus,
            ParkCount = parkCount,
        };
    }
}
