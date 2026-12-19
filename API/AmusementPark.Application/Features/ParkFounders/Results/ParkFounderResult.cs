using AmusementPark.Core.Domain.Parks;
using AmusementPark.Core.Localization;

namespace AmusementPark.Application.Features.ParkFounders.Results;

/// <summary>
/// Résultat applicatif de lecture d'un fondateur de parcs, enrichi du
/// nombre de parcs publics rattachés (consommé par le front pour appliquer
/// le prédicat SEO partagé des références).
/// </summary>
public sealed class ParkFounderResult
{
    /// <summary>
    /// Identifiant du fondateur.
    /// </summary>
    public string? Id { get; init; }

    /// <summary>
    /// Nom du fondateur.
    /// </summary>
    public string Name { get; init; } = string.Empty;

    /// <summary>
    /// Métier ou rôle principal.
    /// </summary>
    public string? Occupation { get; init; }

    /// <summary>
    /// Date de naissance, au format libre ou ISO selon la donnée disponible.
    /// </summary>
    public string? BirthDate { get; init; }

    /// <summary>
    /// Date de décès éventuelle, au format libre ou ISO selon la donnée disponible.
    /// </summary>
    public string? DeathDate { get; init; }

    /// <summary>
    /// Lieu de naissance.
    /// </summary>
    public string? BirthPlace { get; init; }

    /// <summary>
    /// Nationalité ou pays de rattachement principal.
    /// </summary>
    public string? NationalityCountryCode { get; init; }

    /// <summary>
    /// Site web de référence.
    /// </summary>
    public string? WebsiteUrl { get; init; }

    /// <summary>
    /// Biographie localisée.
    /// </summary>
    public IReadOnlyCollection<LocalizedText> Biography { get; init; } = Array.Empty<LocalizedText>();

    /// <summary>
    /// Nombre de parcs publiquement découvrables rattachés au fondateur.
    /// </summary>
    public int ParkCount { get; init; }

    /// <summary>
    /// Construit le résultat à partir de l'entité et du compteur de parcs publics.
    /// </summary>
    public static ParkFounderResult FromEntity(ParkFounder entity, int parkCount)
    {
        ArgumentNullException.ThrowIfNull(entity);
        return new ParkFounderResult
        {
            Id = entity.Id,
            Name = entity.Name,
            Occupation = entity.Occupation,
            BirthDate = entity.BirthDate,
            DeathDate = entity.DeathDate,
            BirthPlace = entity.BirthPlace,
            NationalityCountryCode = entity.NationalityCountryCode,
            WebsiteUrl = entity.WebsiteUrl,
            Biography = entity.Biography,
            ParkCount = parkCount,
        };
    }
}
