namespace AmusementPark.Core.Domain.SocialPublishing;

/// <summary>
/// État du commentaire porteur du lien pour une publication au format
/// <see cref="SocialPublicationFormat.PhotoWithLinkComment"/>.
/// <see cref="NotApplicable"/> vaut pour le format lien et pour les
/// publications créées avant l'introduction du format.
/// </summary>
public enum SocialPublicationCommentStatus
{
    NotApplicable = 0,
    Pending = 1,
    Published = 2,
    Missing = 3,
}
