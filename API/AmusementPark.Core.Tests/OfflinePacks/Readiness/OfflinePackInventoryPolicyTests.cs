using AmusementPark.Core.OfflinePacks.Readiness;
using Xunit;

namespace AmusementPark.Core.Tests.OfflinePacks.Readiness;

public sealed class OfflinePackInventoryPolicyTests
{
    private static readonly string[] Catalogue = ["catalog", "items", "points", "zones"];

    [Theory]
    [InlineData("essential", 0, 0, true)]
    [InlineData("essential", 1, 0, false)]
    [InlineData("essential", 0, 1, false)]
    [InlineData("complete", 0, 0, false)]
    [InlineData("complete", 1, 0, true)]
    [InlineData("complete", 0, 1, true)]
    [InlineData("complete", 8, 1, true)]
    [InlineData("complete", 9, 0, false)]
    [InlineData("complete", 0, 2, false)]
    [InlineData("unknown", 0, 0, false)]
    public void TierAndMediaBoundsAreEnforced(string tier, int images, int plans, bool expected)
    {
        string[] roles = Catalogue.Concat(Enumerable.Repeat("image", images))
            .Concat(Enumerable.Repeat("plan", plans)).ToArray();
        Assert.Equal(expected, Eligible(tier, roles, plan: plans > 0));
    }

    [Theory]
    [InlineData("catalog")]
    [InlineData("items")]
    [InlineData("points")]
    [InlineData("zones")]
    public void EveryCatalogueRoleIsRequiredExactlyOnce(string role)
    {
        Assert.False(Eligible("essential", Catalogue.Where(x => x != role).ToArray()));
        Assert.False(Eligible("complete", Catalogue.Append(role).Append("image").ToArray()));
    }

    [Theory]
    [InlineData("map")]
    [InlineData("hours")]
    [InlineData("pricing")]
    [InlineData("restrictions")]
    [InlineData("live")]
    [InlineData("routing")]
    [InlineData("unknown")]
    public void UnsupportedInventoryRoleIsRejected(string role) =>
        Assert.False(Eligible("complete", Catalogue.Append("image").Append(role).ToArray()));

    [Theory]
    [InlineData("catalog")]
    [InlineData("map")]
    [InlineData("hours")]
    [InlineData("pricing")]
    [InlineData("restrictions")]
    [InlineData("live")]
    [InlineData("routing")]
    [InlineData("plan")]
    public void UnsupportedOrContradictoryReadinessIsRejected(string flag)
    {
        Assert.False(OfflinePackInventoryPolicy.IsEligible("essential", Catalogue,
            flag != "catalog", flag == "map", flag == "plan", flag == "hours",
            flag == "pricing", flag == "restrictions", flag == "live", flag == "routing"));
    }

    [Fact]
    public void SignedPlanMustBeDeclaredReady() =>
        Assert.False(Eligible("complete", Catalogue.Append("plan").ToArray()));

    private static bool Eligible(string tier, IReadOnlyList<string> roles, bool plan = false) =>
        OfflinePackInventoryPolicy.IsEligible(tier, roles, true, false, plan, false, false, false, false, false);
}
