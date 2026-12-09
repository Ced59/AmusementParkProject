using AmusementPark.Application.Features.OfflinePacks.Models;
using Xunit;

namespace AmusementPark.Application.Tests.Features.OfflinePacks;

public sealed class OfflinePackStorageLimitsTests
{
    [Fact]
    public void BoundsAndCanonicalDigestAreRequired()
    {
        string hash = new string('a',64);
        Assert.True(OfflinePackStorageLimits.IsValid(hash, 1));
        Assert.True(OfflinePackStorageLimits.IsValid(hash, 256 * 1024));
        Assert.False(OfflinePackStorageLimits.IsValid(hash, 0));
        Assert.False(OfflinePackStorageLimits.IsValid(hash, 256 * 1024 + 1));
        Assert.False(OfflinePackStorageLimits.IsValid(hash.ToUpperInvariant(), 1));
        Assert.False(OfflinePackStorageLimits.IsValid("../other", 1));
        Assert.Equal(128L * 1024 * 1024, OfflinePackStorageLimits.MaximumReservedBytes);
    }
}
