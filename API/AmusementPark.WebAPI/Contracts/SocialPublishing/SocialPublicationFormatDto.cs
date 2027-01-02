using System.Text.Json.Serialization;

namespace AmusementPark.WebAPI.Contracts.SocialPublishing;

[JsonConverter(typeof(JsonStringEnumConverter))]
public enum SocialPublicationFormatDto
{
    Link = 0,
    PhotoWithLinkComment = 1,
}
