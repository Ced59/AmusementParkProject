namespace AmusementPark.Infrastructure.Tests.Services.OfflinePacks;

public sealed class PilotAuthorityFixtureClock(DateTimeOffset now) : TimeProvider
{
    public override DateTimeOffset GetUtcNow() => now;
}
