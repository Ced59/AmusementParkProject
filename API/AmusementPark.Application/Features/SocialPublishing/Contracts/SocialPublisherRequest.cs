using AmusementPark.Application.Common.Results;
using AmusementPark.Core.Domain.Images;
using AmusementPark.Core.Domain.SocialPublishing;

namespace AmusementPark.Application.Features.SocialPublishing.Contracts;

public sealed record SocialPublisherRequest(
    string Message,
    string Url,
    SocialPublicationFormat Format = SocialPublicationFormat.Link,
    string? ImageUrl = null,
    string? LinkCommentMessage = null);
