namespace AmusementPark.Core.Domain.SocialPublishing;

/// <summary>
/// Format d'une publication sociale. <see cref="Link"/> est le comportement
/// historique (post de lien, image par l'aperçu Open Graph) et la valeur des
/// publications créées avant l'introduction du format : un document sans
/// champ vaut <see cref="Link"/>. <see cref="PhotoWithLinkComment"/> publie
/// un post photo natif et poste le lien de la page en premier commentaire ;
/// c'est le format par défaut des nouvelles publications quand la requête
/// ne précise pas de format.
/// </summary>
public enum SocialPublicationFormat
{
    Link = 0,
    PhotoWithLinkComment = 1,
}
