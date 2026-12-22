namespace AmusementPark.Core.Domain.History;

public sealed record HistoricalSubject
{
    public HistoricalSubject(
        HistoricalSubjectType type,
        string id,
        string historicalLabel,
        HistoricalSubjectPublicationPolicy publicationPolicy,
        string? contextParkId = null,
        string? parkItemClassification = null,
        string? currentName = null)
    {
        if (!Enum.IsDefined(type) || !Enum.IsDefined(publicationPolicy))
        {
            throw Invalid(
                HistoricalPersistenceErrorCodes.InvalidEnum,
                "The historical subject type or publication policy is invalid.");
        }

        this.Type = type;
        this.Id = Normalize(id, 200, nameof(id));
        this.HistoricalLabel = Normalize(historicalLabel, 300, nameof(historicalLabel));
        this.PublicationPolicy = publicationPolicy;
        this.ContextParkId = type == HistoricalSubjectType.Park
            ? this.Id
            : NormalizeOptional(contextParkId, 200, nameof(contextParkId));
        this.ParkItemClassification = NormalizeOptional(
            parkItemClassification,
            200,
            nameof(parkItemClassification));
        this.CurrentName = NormalizeOptional(
            currentName,
            300,
            nameof(currentName));
    }

    public HistoricalSubjectType Type { get; }

    public string Id { get; }

    public string HistoricalLabel { get; }

    public HistoricalSubjectPublicationPolicy PublicationPolicy { get; }

    /// <summary>
    /// Identifiant durable du parc auquel rattacher ce sujet dans les vues historiques.
    /// Il permet de retrouver une cible retirée sans dépendre de son document courant.
    /// </summary>
    public string? ContextParkId { get; }

    /// <summary>
    /// Classification courante du lieu (nom de catégorie ou de type détaillé)
    /// lorsque le sujet est un <see cref="HistoricalSubjectType.ParkItem"/>
    /// construit depuis le lieu actuel du parc. Elle vaut <c>null</c> quand la
    /// classification est inconnue, par exemple pour un sujet reconstruit
    /// depuis un fait canonique ou la persistance.
    /// </summary>
    public string? ParkItemClassification { get; }

    /// <summary>
    /// Nom actuel de l'entité (parc, lieu ou zone) lorsque le sujet est
    /// construit depuis le catalogue courant du parc. Elle vaut <c>null</c>
    /// quand le nom actuel est inconnu : sujet reconstruit depuis un fait
    /// canonique ou la persistance, ou entité courante sans nom renseigné.
    /// Elle n'est jamais persistée avec le sujet.
    /// </summary>
    public string? CurrentName { get; }

    private static string Normalize(string value, int maximumLength, string parameterName)
    {
        string normalizedValue = value?.Trim() ?? string.Empty;
        if (normalizedValue.Length == 0
            || normalizedValue.Length > maximumLength
            || normalizedValue.Any(char.IsControl))
        {
            throw Invalid(
                HistoricalPersistenceErrorCodes.InvalidIdentifier,
                "A historical subject requires a valid identifier and label.",
                parameterName);
        }

        return normalizedValue;
    }

    private static string? NormalizeOptional(string? value, int maximumLength, string parameterName)
    {
        if (string.IsNullOrWhiteSpace(value))
        {
            return null;
        }

        return Normalize(value, maximumLength, parameterName);
    }

    private static HistoricalPersistenceValidationException Invalid(
        string code,
        string message,
        string? parameterName = null)
    {
        return new HistoricalPersistenceValidationException(code, message, parameterName);
    }
}
