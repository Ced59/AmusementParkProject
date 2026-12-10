namespace AmusementPark.Application.Tests.Features.OfflinePacks;

internal sealed class OfflinePackTestLockHandle : IAsyncDisposable
{
    public int DisposeCount { get; private set; }
    public ValueTask DisposeAsync()
    {
        DisposeCount++;
        return ValueTask.CompletedTask;
    }
}
