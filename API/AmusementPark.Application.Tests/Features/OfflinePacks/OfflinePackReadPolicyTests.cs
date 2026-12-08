using AmusementPark.Application.Features.OfflinePacks.Readiness;
using Xunit;

namespace AmusementPark.Application.Tests.Features.OfflinePacks;

public sealed class OfflinePackReadPolicyTests
{
    private static readonly DateTimeOffset Now = new(2026, 12, 8, 0, 0, 0, TimeSpan.Zero);

    private static OfflinePackReadIdentity Identity() =>
        new("fixture-park", "fr", "essential", "r2", 2, new string('a', 64), new string('b', 64));

    private static OfflinePackReadEvidence Evidence(OfflinePackReadIdentity id) =>
        new(id, id, true, true, true, true, true, true, true, Now.AddMinutes(1));

    [Fact]
    public void ExactCurrentQualifiedPublicIdentityIsAvailable()
    {
        OfflinePackReadIdentity id = Identity();
        Assert.Equal(OfflinePackReadDecision.Available, OfflinePackReadPolicy.Evaluate(id, Evidence(id), Now));
    }

    [Theory]
    [InlineData(false)]
    [InlineData(null)]
    public void HiddenOrUnknownVisibilityNeverRevealsAvailability(bool? visible)
    {
        OfflinePackReadIdentity id = Identity();
        Assert.Equal(OfflinePackReadDecision.Hidden,
            OfflinePackReadPolicy.Evaluate(id, Evidence(id) with { PubliclyVisible = visible }, Now));
        Assert.Equal(OfflinePackReadDecision.Hidden, OfflinePackReadPolicy.Evaluate(id, null, Now));
    }

    [Theory]
    [InlineData("pilot")]
    [InlineData("clock")]
    [InlineData("rights")]
    [InlineData("trust")]
    [InlineData("objects")]
    [InlineData("withdrawal")]
    public void FalseOrUnknownEvidenceFailsClosed(string field)
    {
        OfflinePackReadIdentity id = Identity();
        foreach (bool? value in new bool?[] { false, null })
        {
            OfflinePackReadEvidence proof = Evidence(id);
            proof = field switch
            {
                "pilot" => proof with { PilotEnabled = value },
                "clock" => proof with { ClockTrusted = value },
                "rights" => proof with { CurrentRightsVerified = value },
                "trust" => proof with { TrustAndCompatibilityVerified = value },
                "objects" => proof with { ObjectsVerified = value },
                "withdrawal" => proof with { NotWithdrawn = value },
                _ => throw new ArgumentOutOfRangeException(nameof(field))
            };
            Assert.Equal(OfflinePackReadDecision.OnlineOnly, OfflinePackReadPolicy.Evaluate(id, proof, Now));
        }
    }

    [Theory]
    [InlineData("park")]
    [InlineData("locale")]
    [InlineData("tier")]
    [InlineData("revision")]
    [InlineData("sequence")]
    [InlineData("envelope")]
    [InlineData("projection")]
    public void EveryIdentityFieldMustMatchBothCurrentAndQualified(string field)
    {
        OfflinePackReadIdentity id = Identity();
        OfflinePackReadIdentity other = field switch
        {
            "park" => id with { ParkId = "other-park" },
            "locale" => id with { Locale = "en" },
            "tier" => id with { Tier = "complete" },
            "revision" => id with { RevisionId = "r1" },
            "sequence" => id with { RevisionSequence = 1 },
            "envelope" => id with { EnvelopeSha256 = new string('c', 64) },
            "projection" => id with { ProjectionSha256 = new string('d', 64) },
            _ => throw new ArgumentOutOfRangeException(nameof(field))
        };
        Assert.Equal(OfflinePackReadDecision.OnlineOnly,
            OfflinePackReadPolicy.Evaluate(id, Evidence(id) with { Current = other }, Now));
        Assert.Equal(OfflinePackReadDecision.OnlineOnly,
            OfflinePackReadPolicy.Evaluate(id, Evidence(id) with { Qualified = other }, Now));
    }

    [Fact]
    public void AbsentPointerApprovalRequestOrDeadlineNeverAuthorizes()
    {
        OfflinePackReadIdentity id = Identity();
        OfflinePackReadEvidence proof = Evidence(id);
        Assert.Equal(OfflinePackReadDecision.OnlineOnly, OfflinePackReadPolicy.Evaluate(null, proof, Now));
        Assert.Equal(OfflinePackReadDecision.OnlineOnly, OfflinePackReadPolicy.Evaluate(id, proof with { Current = null }, Now));
        Assert.Equal(OfflinePackReadDecision.OnlineOnly, OfflinePackReadPolicy.Evaluate(id, proof with { Qualified = null }, Now));
        Assert.Equal(OfflinePackReadDecision.OnlineOnly, OfflinePackReadPolicy.Evaluate(id, proof with { EvidenceExpiresAtUtc = null }, Now));
        Assert.Equal(OfflinePackReadDecision.OnlineOnly, OfflinePackReadPolicy.Evaluate(id, proof, Now.AddMinutes(1)));
        Assert.Equal(OfflinePackReadDecision.OnlineOnly, OfflinePackReadPolicy.Evaluate(id, proof, Now.AddMinutes(2)));
    }

    [Fact]
    public void MatchingMalformedIdentityNeverAuthorizes()
    {
        OfflinePackReadIdentity id = Identity();
        OfflinePackReadIdentity[] invalid =
        [
            id with { ParkId = "../private" }, id with { Locale = "xx" }, id with { Tier = "all" },
            id with { RevisionId = "" }, id with { RevisionSequence = 0 }, id with { RevisionSequence = (long)int.MaxValue + 1 },
            id with { EnvelopeSha256 = "fake" }, id with { ProjectionSha256 = new string('A', 64) }
        ];
        foreach (OfflinePackReadIdentity item in invalid)
        {
            Assert.Equal(OfflinePackReadDecision.OnlineOnly, OfflinePackReadPolicy.Evaluate(item, Evidence(item), Now));
        }
    }
}
