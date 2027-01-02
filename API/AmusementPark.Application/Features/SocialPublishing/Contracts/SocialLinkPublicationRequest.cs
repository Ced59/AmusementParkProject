using AmusementPark.Application.Common.Results;
using AmusementPark.Core.Domain.Images;
using AmusementPark.Core.Domain.SocialPublishing;

namespace AmusementPark.Application.Features.SocialPublishing.Contracts;

public sealed record SocialLinkPublicationRequest(
    SocialNetwork Network,
    string? Message,
    string? Url,
    string? PreviewImageId = null,
    SocialPublicationFormat? Format = null,
    string? ResolvedImageId = null,
    string? ResolvedImageUrl = null);
