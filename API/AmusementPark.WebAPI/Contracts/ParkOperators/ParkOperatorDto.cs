using System.Collections.Generic;
using System.ComponentModel.DataAnnotations;
using AmusementPark.WebAPI.Contracts.Common;

namespace AmusementPark.WebAPI.Contracts.ParkOperators;

/// <summary>
/// Contrat HTTP retourné pour un exploitant de parc.
/// </summary>
public sealed class ParkOperatorDto
{
    /// <summary>
    /// Identifiant de l'exploitant.
    /// </summary>
    public string? Id { get; set; }

    /// <summary>
    /// Nom de l'exploitant.
    /// </summary>
    public string Name { get; set; } = string.Empty;

    /// <summary>
    /// Nom légal ou complet, si différent du nom d'affichage.
    /// </summary>
    [MaxLength(240)]
    public string? LegalName { get; set; }

    /// <summary>
    /// Année de création.
    /// </summary>
    public int? FoundedYear { get; set; }

    /// <summary>
    /// Année de fin d'activité éventuelle.
    /// </summary>
    public int? ClosedYear { get; set; }

    /// <summary>
    /// Coordonnées facultatives.
    /// </summary>
    public ParkReferenceContactDetailsDto? ContactDetails { get; set; }

    /// <summary>
    /// Description localisée.
    /// </summary>
    public List<LocalizedTextDto> Description { get; set; } = new();

    /// <summary>
    /// Statut de revue interne back-office.
    /// </summary>
    public AdminReviewStatusDto AdminReviewStatus { get; set; } = AdminReviewStatusDto.Validated;

    /// <summary>
    /// Nombre de parcs publiquement découvrables rattachés (lecture par identifiant uniquement).
    /// </summary>
    public int ParkCount { get; set; }
}
