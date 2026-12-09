namespace AmusementPark.WebAPI.Responses;

/// <summary>HTTP response metadata for a previously authorized immutable pack representation.
/// No storage access or authorization is performed by this value.</summary>
public sealed record OfflinePackTransferPlan(
    int StatusCode, long Offset, long ContentLength, string ETag, string? ContentRange, bool WriteBody);
