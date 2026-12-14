using AmusementPark.Core.OfflinePacks.Publication;
using Xunit;

namespace AmusementPark.Core.Tests.OfflinePacks.Publication;

public sealed class OfflinePackGenerationEligibilityTests
{
    private static readonly (string ParkId, string Locale, string Tier) Scope = ("park", "fr", "essential");
    private static readonly string[] UsedIds = ["r1", "r2", "r3"];

    [Theory]
    [InlineData(3, "r4", false)]
    [InlineData(2, "r4", false)]
    [InlineData(4, "r1", false)]
    [InlineData(4, "r2", false)]
    [InlineData(4, "r3", false)]
    [InlineData(4, "r4", true)]
    public void AdvancementRejectsRollbackAndAnyUsedIdentity(long sequence, string revisionId, bool expected)
    {
        Assert.Equal(expected, OfflinePackGenerationEligibility.CanAdvance(
            Scope, Scope, 3, sequence, revisionId, UsedIds, 1, 2));
    }

    [Fact]
    public void ScopeMustMatchExactly()
    {
        Assert.False(OfflinePackGenerationEligibility.CanAdvance(
            Scope, ("other", "fr", "essential"), 3, 4, "r4", UsedIds, 1, 2));
        Assert.False(OfflinePackGenerationEligibility.CanAdvance(
            Scope, ("park", "en", "essential"), 3, 4, "r4", UsedIds, 1, 2));
        Assert.False(OfflinePackGenerationEligibility.CanAdvance(
            Scope, ("park", "fr", "complete"), 3, 4, "r4", UsedIds, 1, 2));
    }

    [Theory]
    [InlineData(4096, 0, true)]
    [InlineData(4096, 1, false)]
    [InlineData(4095, 1, true)]
    [InlineData(4095, 2, false)]
    [InlineData(4094, 2, true)]
    [InlineData(4097, 0, false)]
    [InlineData(-1, 0, false)]
    public void CapacityAccountsForPointersToRetire(int retired, int additional, bool expected)
    {
        Assert.Equal(expected, OfflinePackGenerationEligibility.CanAdvance(
            Scope, Scope, 5000, 5001, "new", UsedIds, retired, additional));
    }
}
