namespace AmusementPark.Infrastructure.Tests.Services.OfflinePacks;

internal sealed class OfflinePackFixtureClock(DateTimeOffset now) : TimeProvider
{
    public override DateTimeOffset GetUtcNow() => now;
}
