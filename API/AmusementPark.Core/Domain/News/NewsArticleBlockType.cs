namespace AmusementPark.Core.Domain.News;

/// <summary>
/// Type d'un bloc de corps d'article d'actualité.
/// </summary>
public enum NewsArticleBlockType
{
    Heading = 0,
    Paragraph = 1,
    Quote = 2,
    Image = 3,
    FactBox = 4,
    SourceNote = 5,
}
