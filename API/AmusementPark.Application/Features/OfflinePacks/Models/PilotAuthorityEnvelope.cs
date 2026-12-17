namespace AmusementPark.Application.Features.OfflinePacks.Models;

/// <summary>Strict wire envelope of the pilot authorities: exactly these two
/// base64url fields, the signature being 64 raw P1363 ES256 bytes.</summary>
public sealed record PilotAuthorityEnvelope(string PayloadBase64Url, string SignatureBase64Url);
