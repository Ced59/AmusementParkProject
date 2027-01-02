namespace AmusementPark.Application.Features.SocialPublishing.Contracts;

public sealed record SocialPublisherCommentLookupResult(
    bool IsSuccess,
    bool IsFound,
    string? ExternalCommentId,
    string? FailureCode,
    string? FailureMessage);
