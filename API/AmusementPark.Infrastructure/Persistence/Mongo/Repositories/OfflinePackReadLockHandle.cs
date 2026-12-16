namespace AmusementPark.Infrastructure.Persistence.Mongo.Repositories;

/// <summary>Release in reverse order after the response body has finished.</summary>
internal sealed class OfflinePackReadLockHandle(IAsyncDisposable readers, IAsyncDisposable generation) : IAsyncDisposable
{
    public async ValueTask DisposeAsync()
    {
        try
        {
            await generation.DisposeAsync();
        }
        finally
        {
            await readers.DisposeAsync();
        }
    }
}
