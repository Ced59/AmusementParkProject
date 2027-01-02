namespace AmusementPark.Application.Features.SocialPublishing.Contracts;

public sealed record SocialPublisherCommentResult(
    bool IsSuccess,
    string? ExternalCommentId,
    string? FailureCode,
    string? FailureMessage);
