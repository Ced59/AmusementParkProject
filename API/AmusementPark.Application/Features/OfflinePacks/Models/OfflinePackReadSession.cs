using AmusementPark.Core.OfflinePacks.Readiness;

namespace AmusementPark.Application.Features.OfflinePacks.Models;

/// <summary>One verified response, not a transferable authorization or cached token.
/// The caller must dispose after writing or aborting the response, not before.</summary>
public sealed class OfflinePackReadSession : IAsyncDisposable
{
    private IAsyncDisposable? fence;

    private OfflinePackReadSession(OfflinePackReadDecision decision, OfflinePackVerifiedArtifact? artifact,
        byte[]? bytes, string? contentType, string? sha256, DateTimeOffset expiresAtUtc, IAsyncDisposable? fence)
    {
        Decision = decision;
        Artifact = artifact;
        Bytes = bytes;
        ContentType = contentType;
        Sha256 = sha256;
        ExpiresAtUtc = expiresAtUtc;
        this.fence = fence;
    }

    public OfflinePackReadDecision Decision { get; }
    public OfflinePackVerifiedArtifact? Artifact { get; }
    public byte[]? Bytes { get; }
    public string? ContentType { get; }
    public string? Sha256 { get; }
    public DateTimeOffset ExpiresAtUtc { get; }

    public static OfflinePackReadSession Denied(OfflinePackReadDecision decision)
    {
        if (decision == OfflinePackReadDecision.Available)
        {
            throw new ArgumentException("Available requires a verified artifact and a live fence.", nameof(decision));
        }
        return new(decision, null, null, null, null, DateTimeOffset.MinValue, null);
    }

    public static OfflinePackReadSession Available(OfflinePackVerifiedArtifact artifact,
        byte[]? bytes, string? contentType, string? sha256, DateTimeOffset expiresAtUtc, IAsyncDisposable fence) =>
        new(OfflinePackReadDecision.Available, artifact, bytes, contentType, sha256, expiresAtUtc, fence);

    public async ValueTask DisposeAsync()
    {
        IAsyncDisposable? owned = Interlocked.Exchange(ref fence, null);
        if (owned is not null)
        {
            await owned.DisposeAsync();
        }
    }
}
