namespace AmusementPark.WebAPI.Contracts.News;

/// <summary>
/// Résultat d'une prévisualisation park data editor d'un article
/// d'actualité : aucun effet de bord, seulement la validation.
/// </summary>
public sealed class NewsArticlePreviewResultDto
{
    public bool CanApply { get; set; }

    public bool IsCompleteForPublication { get; set; }

    public List<string> Errors { get; set; } = new();

    public List<string> PublicationProblems { get; set; } = new();
}
