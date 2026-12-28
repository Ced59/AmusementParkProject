namespace AmusementPark.Core.Domain.News;

/// <summary>
/// État éditorial d'un article d'actualité autonome.
/// </summary>
public enum NewsArticleStatus
{
    Draft = 0,
    InReview = 1,
    Published = 2,
    Retracted = 3,
}
