using AmusementPark.WebAPI.Contracts.Common;
using System.Text.Json.Serialization;

namespace AmusementPark.WebAPI.Contracts.SocialPublishing;

public sealed class PublishSocialLinkRequestDto
{
    public SocialNetworkDto Network { get; set; } = SocialNetworkDto.Facebook;

    public string? Message { get; set; }

    public string? Url { get; set; }

    public string? PreviewImageId { get; set; }

    /// <summary>
    /// Format de publication demandé. Absent = format par défaut du
    /// service (photo avec lien en premier commentaire).
    /// </summary>
    public SocialPublicationFormatDto? Format { get; set; }
}
