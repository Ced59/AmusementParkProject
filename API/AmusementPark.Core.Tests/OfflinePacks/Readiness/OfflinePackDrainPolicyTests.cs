using AmusementPark.Core.OfflinePacks.Readiness;
using Xunit;

namespace AmusementPark.Core.Tests.OfflinePacks.Readiness;

public sealed class OfflinePackDrainPolicyTests
{
    private static readonly DateTimeOffset Now = new(2026, 12, 9, 0, 0, 0, TimeSpan.Zero);
    private static readonly OfflinePackReadIdentity Identity =
        new("fixture-park", "fr", "essential", "r2", 2, new string('a', 64), new string('b', 64));

    private static OfflinePackDrainEvidence Evidence() =>
        new(Identity, 7, 7, true, true, 0, true, true, null, true, true, Now.AddMinutes(1));

    private static OfflinePackDrainDecision Decide(OfflinePackDrainEvidence? evidence) =>
        OfflinePackDrainPolicy.Evaluate(Identity, 7, evidence, Now);

    [Fact]
    public void ExactClosedEpochCompleteDrainAndGenerationMutexAreRequired()
    {
        OfflinePackDrainEvidence proof = Evidence();
        Assert.Equal(OfflinePackDrainDecision.PurgeEligible, Decide(proof));
        Assert.Equal(OfflinePackDrainDecision.DrainedAwaitingGenerationLock,
            Decide(proof with { GenerationMutexHeld = false }));
        Assert.Equal(OfflinePackDrainDecision.DrainedAwaitingGenerationLock,
            Decide(proof with { GenerationMutexHeld = null }));
        Assert.Equal(OfflinePackDrainDecision.Blocked, Decide(null));
        Assert.Equal(OfflinePackDrainDecision.Blocked, Decide(proof with { Publication = Identity with { RevisionSequence = 1 } }));
        Assert.Equal(OfflinePackDrainDecision.Blocked, Decide(proof with { ClosedAdmissionEpoch = 8 }));
        Assert.Equal(OfflinePackDrainDecision.Blocked, Decide(proof with { ObservedDrainEpoch = 6 }));
        Assert.Equal(OfflinePackDrainDecision.Blocked, OfflinePackDrainPolicy.Evaluate(Identity, 0, proof, Now));
    }

    [Theory]
    [InlineData(false)]
    [InlineData(null)]
    public void MissingOrNegativeTerminationAndAdmissionProofBlocksPurge(bool? value)
    {
        OfflinePackDrainEvidence proof = Evidence();
        Assert.Equal(OfflinePackDrainDecision.Blocked, Decide(proof with { AdmissionClosed = value }));
        Assert.Equal(OfflinePackDrainDecision.Blocked, Decide(proof with { ReaderAccountingComplete = value }));
        Assert.Equal(OfflinePackDrainDecision.Blocked, Decide(proof with { AllReaderTerminationsConfirmed = value }));
        Assert.Equal(OfflinePackDrainDecision.Blocked, Decide(proof with { ClockTrusted = value }));
    }

    [Fact]
    public void ZeroReadersAloneDoesNotProveClosureAndEvidenceExpiresStrictly()
    {
        OfflinePackDrainEvidence proof = Evidence();
        Assert.Equal(OfflinePackDrainDecision.Blocked, Decide(proof with { ActiveReaderCount = 1 }));
        Assert.Equal(OfflinePackDrainDecision.Blocked, Decide(proof with { ActiveReaderCount = null }));
        Assert.Equal(OfflinePackDrainDecision.Blocked, Decide(proof with { ActiveReaderCount = -1 }));
        Assert.Equal(OfflinePackDrainDecision.Blocked, Decide(proof with { AllReaderTerminationsConfirmed = false }));
        Assert.Equal(OfflinePackDrainDecision.Blocked, Decide(proof with { EvidenceExpiresAtUtc = Now }));
        Assert.Equal(OfflinePackDrainDecision.Blocked, Decide(proof with { EvidenceExpiresAtUtc = null }));
    }

    [Fact]
    public void LinkInventoryMustBeKnownAndEveryPossibleLinkExpired()
    {
        OfflinePackDrainEvidence proof = Evidence();
        Assert.Equal(OfflinePackDrainDecision.Blocked, Decide(proof with { NoDirectLinksIssued = null }));
        Assert.Equal(OfflinePackDrainDecision.Blocked, Decide(proof with { NoDirectLinksIssued = false }));
        Assert.Equal(OfflinePackDrainDecision.Blocked, Decide(proof with { LatestLinkExpiryUtc = Now }));
        Assert.Equal(OfflinePackDrainDecision.Blocked, Decide(proof with { NoDirectLinksIssued = false, LatestLinkExpiryUtc = Now.AddTicks(1) }));
        Assert.Equal(OfflinePackDrainDecision.PurgeEligible, Decide(proof with { NoDirectLinksIssued = false, LatestLinkExpiryUtc = Now }));
        Assert.Equal(OfflinePackDrainDecision.Blocked,
            Decide(proof with { NoDirectLinksIssued = false, LatestLinkExpiryUtc = Now, AllReaderTerminationsConfirmed = false }));
    }
}
