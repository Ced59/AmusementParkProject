using AmusementPark.Core.Domain.History;
using Xunit;

namespace AmusementPark.Core.Tests.Domain.History;

public sealed class ParkHistoricalSnapshotBuilderTests
{
    private static readonly DateTime RecordedAtUtc = new DateTime(
        2026,
        9,
        26,
        12,
        0,
        0,
        DateTimeKind.Utc);

    private static readonly HistoricalSubject Subject = new HistoricalSubject(
        HistoricalSubjectType.ParkItem,
        "attraction-1",
        "Attraction exemple",
        HistoricalSubjectPublicationPolicy.FollowCurrentSubject);

    private readonly IParkHistoricalSnapshotBuilder builder = new ParkHistoricalSnapshotBuilder();

    [Fact]
    public void Build_WithoutEligibleLifecycleFact_ReturnsUnknown()
    {
        HistoricalSubjectSnapshot snapshot = this.BuildSubject(
            HistoricalInstant.ForDay(2000, 1, 1),
            Array.Empty<HistoricalFact>());

        Assert.Equal(HistoricalOperationalState.Unknown, snapshot.OperationalState);
        Assert.Equal(HistoricalPresenceExtent.None, snapshot.PresenceExtent);
        Assert.Contains(
            snapshot.Reasons,
            reason => reason.Code == HistoricalSnapshotReasonCode.NoEligibleLifecycleFact);
    }

    [Fact]
    public void Build_OnConfirmedOpeningDay_ReturnsKnownOpen()
    {
        HistoricalFact opening = CreateLifecycleFact(
            HistoricalFactType.Opening,
            HistoricalDate.ForDay(1998, 5, 12),
            LifecycleBoundaryMeaning.FirstOperatingDay);

        HistoricalSubjectSnapshot snapshot = this.BuildSubject(
            HistoricalInstant.ForDay(1998, 5, 12),
            new[] { opening });

        Assert.Equal(HistoricalOperationalState.KnownOpen, snapshot.OperationalState);
        Assert.Equal(HistoricalPresenceExtent.EntireRequestedPeriod, snapshot.PresenceExtent);
        Assert.Equal(
            new HistoricalPresenceInterval(new DateOnly(1998, 5, 12), new DateOnly(1998, 5, 12)),
            Assert.Single(snapshot.ConfirmedPresenceIntervals));
    }

    [Fact]
    public void Build_BeforeConfirmedInitialOpening_ReturnsKnownClosed()
    {
        HistoricalFact opening = CreateLifecycleFact(
            HistoricalFactType.Opening,
            HistoricalDate.ForDay(1998, 5, 12),
            LifecycleBoundaryMeaning.FirstOperatingDay);

        HistoricalSubjectSnapshot snapshot = this.BuildSubject(
            HistoricalInstant.ForDay(1998, 5, 11),
            new[] { opening });

        Assert.Equal(HistoricalOperationalState.KnownClosed, snapshot.OperationalState);
        Assert.Contains(
            snapshot.Reasons,
            reason => reason.Code == HistoricalSnapshotReasonCode.BeforeConfirmedInitialOpening);
    }

    [Fact]
    public void Build_ForOpeningKnownOnlyByYear_ReportsPartialConfirmedPresence()
    {
        HistoricalFact opening = CreateLifecycleFact(
            HistoricalFactType.Opening,
            HistoricalDate.ForYear(1998),
            LifecycleBoundaryMeaning.FirstOperatingDay);

        HistoricalSubjectSnapshot snapshot = this.BuildSubject(
            HistoricalInstant.ForYear(1998),
            new[] { opening });

        Assert.Equal(HistoricalOperationalState.KnownOpen, snapshot.OperationalState);
        Assert.Equal(HistoricalPresenceExtent.PartOfRequestedPeriod, snapshot.PresenceExtent);
        Assert.Equal(
            new HistoricalPresenceInterval(new DateOnly(1998, 12, 31), new DateOnly(1998, 12, 31)),
            Assert.Single(snapshot.ConfirmedPresenceIntervals));
        Assert.Contains(
            snapshot.Reasons,
            reason => reason.Code == HistoricalSnapshotReasonCode.PartialLifecycleBoundary);
    }

    [Fact]
    public void Build_InsidePartialOpeningBoundary_ReturnsPossiblyOpen()
    {
        HistoricalFact opening = CreateLifecycleFact(
            HistoricalFactType.Opening,
            HistoricalDate.ForYear(1998),
            LifecycleBoundaryMeaning.FirstOperatingDay);

        HistoricalSubjectSnapshot snapshot = this.BuildSubject(
            HistoricalInstant.ForDay(1998, 6, 1),
            new[] { opening });

        Assert.Equal(HistoricalOperationalState.PossiblyOpen, snapshot.OperationalState);
    }

    [Fact]
    public void Build_AfterVerifiedBoundedOpening_AppliesTransition()
    {
        HistoricalFact opening = CreateLifecycleFact(
            HistoricalFactType.Opening,
            HistoricalDate.ForYear(2000, qualifier: DateQualifier.Before),
            LifecycleBoundaryMeaning.FirstOperatingDay);

        HistoricalSubjectSnapshot snapshot = this.BuildSubject(
            HistoricalInstant.ForDay(2001, 1, 1),
            new[] { opening });

        Assert.Equal(HistoricalOperationalState.KnownOpen, snapshot.OperationalState);
    }

    [Fact]
    public void Build_BeforeVerifiedOpenEndedOpening_ReturnsKnownClosed()
    {
        HistoricalFact opening = CreateLifecycleFact(
            HistoricalFactType.Opening,
            HistoricalDate.ForYear(2000, qualifier: DateQualifier.After),
            LifecycleBoundaryMeaning.FirstOperatingDay);

        HistoricalSubjectSnapshot snapshot = this.BuildSubject(
            HistoricalInstant.ForDay(2000, 6, 1),
            new[] { opening });

        Assert.Equal(HistoricalOperationalState.KnownClosed, snapshot.OperationalState);
    }

    [Fact]
    public void Build_BetweenDefinitiveClosureAndReopening_ReturnsKnownClosed()
    {
        HistoricalFact[] facts =
        {
            CreateLifecycleFact(
                HistoricalFactType.Opening,
                HistoricalDate.ForDay(2000, 1, 1),
                LifecycleBoundaryMeaning.FirstOperatingDay),
            CreateLifecycleFact(
                HistoricalFactType.DefinitiveClosure,
                HistoricalDate.ForDay(2005, 6, 1),
                LifecycleBoundaryMeaning.FirstClosedDay),
            CreateLifecycleFact(
                HistoricalFactType.Reopening,
                HistoricalDate.ForDay(2007, 3, 1),
                LifecycleBoundaryMeaning.FirstOperatingDay),
        };

        HistoricalSubjectSnapshot closedSnapshot = this.BuildSubject(
            HistoricalInstant.ForDay(2006, 1, 1),
            facts);
        HistoricalSubjectSnapshot reopenedSnapshot = this.BuildSubject(
            HistoricalInstant.ForDay(2008, 1, 1),
            facts);

        Assert.Equal(HistoricalOperationalState.KnownClosed, closedSnapshot.OperationalState);
        Assert.Equal(HistoricalOperationalState.KnownOpen, reopenedSnapshot.OperationalState);
        Assert.Contains(
            reopenedSnapshot.Reasons,
            reason => reason.Code == HistoricalSnapshotReasonCode.InconsistentLifecycleSequence);
    }

    [Fact]
    public void Build_OnLastOperatingDay_KeepsSubjectOpenUntilNextDay()
    {
        HistoricalFact[] facts =
        {
            CreateLifecycleFact(
                HistoricalFactType.Opening,
                HistoricalDate.ForDay(2000, 1, 1),
                LifecycleBoundaryMeaning.FirstOperatingDay),
            CreateLifecycleFact(
                HistoricalFactType.DefinitiveClosure,
                HistoricalDate.ForDay(2005, 6, 1),
                LifecycleBoundaryMeaning.LastOperatingDay),
        };

        HistoricalSubjectSnapshot lastOperatingDay = this.BuildSubject(
            HistoricalInstant.ForDay(2005, 6, 1),
            facts);
        HistoricalSubjectSnapshot nextDay = this.BuildSubject(
            HistoricalInstant.ForDay(2005, 6, 2),
            facts);

        Assert.Equal(HistoricalOperationalState.KnownOpen, lastOperatingDay.OperationalState);
        Assert.Equal(HistoricalOperationalState.KnownClosed, nextDay.OperationalState);
    }

    [Fact]
    public void Build_InsideCoarseLastOperatingBoundary_PreservesActivityEvidence()
    {
        HistoricalFact closure = CreateLifecycleFact(
            HistoricalFactType.DefinitiveClosure,
            HistoricalDate.ForYear(2000),
            LifecycleBoundaryMeaning.LastOperatingDay);

        HistoricalSubjectSnapshot earliest = this.BuildSubject(
            HistoricalInstant.ForDay(2000, 1, 1),
            new[] { closure });
        HistoricalSubjectSnapshot middle = this.BuildSubject(
            HistoricalInstant.ForDay(2000, 6, 1),
            new[] { closure });

        Assert.Equal(HistoricalOperationalState.KnownOpen, earliest.OperationalState);
        Assert.Equal(HistoricalOperationalState.PossiblyOpen, middle.OperationalState);
    }

    [Theory]
    [InlineData(DateQualifier.Before, 1999)]
    [InlineData(DateQualifier.After, 2001)]
    public void Build_InsideOpenEndedLastOperatingBoundary_PreservesPossibleActivity(
        DateQualifier qualifier,
        int requestedYear)
    {
        HistoricalFact closure = CreateLifecycleFact(
            HistoricalFactType.DefinitiveClosure,
            HistoricalDate.ForYear(2000, qualifier: qualifier),
            LifecycleBoundaryMeaning.LastOperatingDay);

        HistoricalSubjectSnapshot snapshot = this.BuildSubject(
            HistoricalInstant.ForDay(requestedYear, 6, 1),
            new[] { closure });

        Assert.Equal(HistoricalOperationalState.PossiblyOpen, snapshot.OperationalState);
    }

    [Fact]
    public void Build_WithOnlyLastOperatingDay_ConfirmsActivityOnThatDay()
    {
        HistoricalFact closure = CreateLifecycleFact(
            HistoricalFactType.DefinitiveClosure,
            HistoricalDate.ForDay(2005, 6, 1),
            LifecycleBoundaryMeaning.LastOperatingDay);

        HistoricalSubjectSnapshot snapshot = this.BuildSubject(
            HistoricalInstant.ForDay(2005, 6, 1),
            new[] { closure });

        Assert.Equal(HistoricalOperationalState.KnownOpen, snapshot.OperationalState);
        Assert.Equal(HistoricalPresenceExtent.EntireRequestedPeriod, snapshot.PresenceExtent);
    }

    [Fact]
    public void Build_AfterUnboundedTemporaryClosure_ReturnsUnknown()
    {
        HistoricalFact[] facts =
        {
            CreateLifecycleFact(
                HistoricalFactType.Opening,
                HistoricalDate.ForDay(2000, 1, 1),
                LifecycleBoundaryMeaning.FirstOperatingDay),
            CreateLifecycleFact(
                HistoricalFactType.TemporaryClosure,
                HistoricalDate.ForDay(2005, 6, 1),
                LifecycleBoundaryMeaning.FirstClosedDay),
        };

        HistoricalSubjectSnapshot snapshot = this.BuildSubject(
            HistoricalInstant.ForDay(2005, 6, 2),
            facts);

        Assert.Equal(HistoricalOperationalState.Unknown, snapshot.OperationalState);
        Assert.Contains(
            snapshot.Reasons,
            reason => reason.Code == HistoricalSnapshotReasonCode.UnboundedTemporaryClosure);
    }

    [Fact]
    public void Build_DayAfterTemporaryLastOperatingDay_ReturnsKnownClosedOnlyThatDay()
    {
        HistoricalFact opening = CreateLifecycleFact(
            HistoricalFactType.Opening,
            HistoricalDate.ForDay(2000, 1, 1),
            LifecycleBoundaryMeaning.FirstOperatingDay);
        HistoricalFact closure = CreateLifecycleFact(
            HistoricalFactType.TemporaryClosure,
            HistoricalDate.ForDay(2005, 6, 1),
            LifecycleBoundaryMeaning.LastOperatingDay);

        HistoricalSubjectSnapshot firstClosedDay = this.BuildSubject(
            HistoricalInstant.ForDay(2005, 6, 2),
            new[] { opening, closure });
        HistoricalSubjectSnapshot laterDay = this.BuildSubject(
            HistoricalInstant.ForDay(2005, 6, 3),
            new[] { opening, closure });

        Assert.Equal(HistoricalOperationalState.KnownClosed, firstClosedDay.OperationalState);
        Assert.Equal(HistoricalOperationalState.Unknown, laterDay.OperationalState);
    }

    [Fact]
    public void Build_OnExactFirstDayOfUnboundedTemporaryClosure_ReturnsKnownClosed()
    {
        HistoricalFact[] facts =
        {
            CreateLifecycleFact(
                HistoricalFactType.Opening,
                HistoricalDate.ForDay(2000, 1, 1),
                LifecycleBoundaryMeaning.FirstOperatingDay),
            CreateLifecycleFact(
                HistoricalFactType.TemporaryClosure,
                HistoricalDate.ForDay(2005, 6, 1),
                LifecycleBoundaryMeaning.FirstClosedDay),
        };

        HistoricalSubjectSnapshot snapshot = this.BuildSubject(
            HistoricalInstant.ForDay(2005, 6, 1),
            facts);

        Assert.Equal(HistoricalOperationalState.KnownClosed, snapshot.OperationalState);
    }

    [Fact]
    public void Build_OnExactFirstDayOfGenericClosure_ReturnsKnownClosedOnlyThatDay()
    {
        HistoricalFact opening = CreateLifecycleFact(
            HistoricalFactType.Opening,
            HistoricalDate.ForDay(2000, 1, 1),
            LifecycleBoundaryMeaning.FirstOperatingDay);
        HistoricalFact closure = CreateLifecycleFact(
            HistoricalFactType.Closure,
            HistoricalDate.ForDay(2005, 6, 1),
            LifecycleBoundaryMeaning.FirstClosedDay);

        HistoricalSubjectSnapshot firstClosedDay = this.BuildSubject(
            HistoricalInstant.ForDay(2005, 6, 1),
            new[] { opening, closure });
        HistoricalSubjectSnapshot laterDay = this.BuildSubject(
            HistoricalInstant.ForDay(2005, 6, 2),
            new[] { opening, closure });

        Assert.Equal(HistoricalOperationalState.KnownClosed, firstClosedDay.OperationalState);
        Assert.Equal(HistoricalOperationalState.Unknown, laterDay.OperationalState);
    }

    [Fact]
    public void Build_DuringTemporaryClosureBoundedByReopening_ReturnsKnownClosed()
    {
        HistoricalFact[] facts =
        {
            CreateLifecycleFact(
                HistoricalFactType.Opening,
                HistoricalDate.ForDay(2000, 1, 1),
                LifecycleBoundaryMeaning.FirstOperatingDay),
            CreateLifecycleFact(
                HistoricalFactType.TemporaryClosure,
                HistoricalDate.ForDay(2005, 6, 1),
                LifecycleBoundaryMeaning.FirstClosedDay),
            CreateLifecycleFact(
                HistoricalFactType.Reopening,
                HistoricalDate.ForDay(2006, 4, 1),
                LifecycleBoundaryMeaning.FirstOperatingDay),
        };

        HistoricalSubjectSnapshot snapshot = this.BuildSubject(
            HistoricalInstant.ForDay(2005, 8, 1),
            facts);

        Assert.Equal(HistoricalOperationalState.KnownClosed, snapshot.OperationalState);
    }

    [Fact]
    public void Build_DuringGenericClosureBoundedByReopening_ReturnsKnownClosed()
    {
        HistoricalFact[] facts =
        {
            CreateLifecycleFact(
                HistoricalFactType.Opening,
                HistoricalDate.ForDay(2000, 1, 1),
                LifecycleBoundaryMeaning.FirstOperatingDay),
            CreateLifecycleFact(
                HistoricalFactType.Closure,
                HistoricalDate.ForDay(2005, 6, 1),
                LifecycleBoundaryMeaning.FirstClosedDay),
            CreateLifecycleFact(
                HistoricalFactType.Reopening,
                HistoricalDate.ForDay(2007, 3, 1),
                LifecycleBoundaryMeaning.FirstOperatingDay),
        };

        HistoricalSubjectSnapshot snapshot = this.BuildSubject(
            HistoricalInstant.ForDay(2006, 1, 1),
            facts);

        Assert.Equal(HistoricalOperationalState.KnownClosed, snapshot.OperationalState);
        Assert.DoesNotContain(
            snapshot.Reasons,
            reason => reason.Code == HistoricalSnapshotReasonCode.UnclassifiedClosure);
    }

    [Fact]
    public void Build_WithYearOnlyReopening_BoundsClosureBeforeItsEnvelope()
    {
        HistoricalFact[] facts =
        {
            CreateLifecycleFact(
                HistoricalFactType.Opening,
                HistoricalDate.ForDay(2000, 1, 1),
                LifecycleBoundaryMeaning.FirstOperatingDay),
            CreateLifecycleFact(
                HistoricalFactType.Closure,
                HistoricalDate.ForDay(2005, 6, 1),
                LifecycleBoundaryMeaning.FirstClosedDay),
            CreateLifecycleFact(
                HistoricalFactType.Reopening,
                HistoricalDate.ForYear(2007),
                LifecycleBoundaryMeaning.FirstOperatingDay),
        };

        HistoricalSubjectSnapshot beforeReopeningEnvelope = this.BuildSubject(
            HistoricalInstant.ForDay(2006, 6, 1),
            facts);
        HistoricalSubjectSnapshot insideReopeningEnvelope = this.BuildSubject(
            HistoricalInstant.ForDay(2007, 6, 1),
            facts);

        Assert.Equal(HistoricalOperationalState.KnownClosed, beforeReopeningEnvelope.OperationalState);
        Assert.Equal(HistoricalOperationalState.PossiblyOpen, insideReopeningEnvelope.OperationalState);
    }

    [Fact]
    public void Build_WithAfterQualifiedReopening_BoundsClosureBeforeItsOpenEnvelope()
    {
        HistoricalFact[] facts =
        {
            CreateLifecycleFact(
                HistoricalFactType.Opening,
                HistoricalDate.ForDay(2000, 1, 1),
                LifecycleBoundaryMeaning.FirstOperatingDay),
            CreateLifecycleFact(
                HistoricalFactType.TemporaryClosure,
                HistoricalDate.ForDay(2005, 6, 1),
                LifecycleBoundaryMeaning.FirstClosedDay),
            CreateLifecycleFact(
                HistoricalFactType.Reopening,
                HistoricalDate.ForYear(2007, qualifier: DateQualifier.After),
                LifecycleBoundaryMeaning.FirstOperatingDay),
        };

        HistoricalSubjectSnapshot beforeReopeningEnvelope = this.BuildSubject(
            HistoricalInstant.ForDay(2006, 6, 1),
            facts);
        HistoricalSubjectSnapshot insideReopeningEnvelope = this.BuildSubject(
            HistoricalInstant.ForDay(2008, 6, 1),
            facts);

        Assert.Equal(HistoricalOperationalState.KnownClosed, beforeReopeningEnvelope.OperationalState);
        Assert.Equal(HistoricalOperationalState.PossiblyOpen, insideReopeningEnvelope.OperationalState);
    }

    [Fact]
    public void Build_OnFiniteEdgeOfBeforeQualifiedOpening_ReturnsKnownOpen()
    {
        HistoricalFact opening = CreateLifecycleFact(
            HistoricalFactType.Opening,
            HistoricalDate.ForYear(2000, qualifier: DateQualifier.Before),
            LifecycleBoundaryMeaning.FirstOperatingDay);

        HistoricalSubjectSnapshot snapshot = this.BuildSubject(
            HistoricalInstant.ForDay(1999, 12, 31),
            new[] { opening });

        Assert.Equal(HistoricalOperationalState.KnownOpen, snapshot.OperationalState);
    }

    [Fact]
    public void Build_AfterApproximateOpening_RemainsPossiblyOpen()
    {
        HistoricalFact opening = CreateLifecycleFact(
            HistoricalFactType.Opening,
            HistoricalDate.ForDay(2000, 1, 1, isApproximate: true),
            LifecycleBoundaryMeaning.FirstOperatingDay);

        HistoricalSubjectSnapshot snapshot = this.BuildSubject(
            HistoricalInstant.ForDay(2000, 1, 2),
            new[] { opening });

        Assert.Equal(HistoricalOperationalState.PossiblyOpen, snapshot.OperationalState);
    }

    [Fact]
    public void Build_BeforeApproximateOpening_RemainsPossiblyOpen()
    {
        HistoricalFact opening = CreateLifecycleFact(
            HistoricalFactType.Opening,
            HistoricalDate.ForDay(2000, 1, 1, isApproximate: true),
            LifecycleBoundaryMeaning.FirstOperatingDay);

        HistoricalSubjectSnapshot snapshot = this.BuildSubject(
            HistoricalInstant.ForDay(1999, 12, 31),
            new[] { opening });

        Assert.Equal(HistoricalOperationalState.PossiblyOpen, snapshot.OperationalState);
    }

    [Fact]
    public void Build_BeforeEstimatedOpening_RemainsPossiblyOpen()
    {
        HistoricalFact opening = CreateLifecycleFact(
            HistoricalFactType.Opening,
            HistoricalDate.ForDay(2000, 1, 1),
            LifecycleBoundaryMeaning.FirstOperatingDay,
            confidence: PeriodBoundaryConfidence.Estimated);

        HistoricalSubjectSnapshot snapshot = this.BuildSubject(
            HistoricalInstant.ForDay(1999, 12, 31),
            new[] { opening });

        Assert.Equal(HistoricalOperationalState.PossiblyOpen, snapshot.OperationalState);
    }

    [Fact]
    public void Build_OnLatestPossibleDayOfUnboundedPartialTemporaryClosure_RemainsPossiblyOpen()
    {
        HistoricalFact[] facts =
        {
            CreateLifecycleFact(
                HistoricalFactType.Opening,
                HistoricalDate.ForDay(1990, 1, 1),
                LifecycleBoundaryMeaning.FirstOperatingDay),
            CreateLifecycleFact(
                HistoricalFactType.TemporaryClosure,
                HistoricalDate.ForYear(2000),
                LifecycleBoundaryMeaning.FirstClosedDay),
        };

        HistoricalSubjectSnapshot snapshot = this.BuildSubject(
            HistoricalInstant.ForDay(2000, 12, 31),
            facts);

        Assert.Equal(HistoricalOperationalState.PossiblyOpen, snapshot.OperationalState);
        Assert.Contains(
            snapshot.Reasons,
            reason => reason.Code == HistoricalSnapshotReasonCode.UnboundedTemporaryClosure);
    }

    [Fact]
    public void Build_DayBeforeExactFirstClosedBoundary_UsesPositiveActivityEvidence()
    {
        HistoricalFact closure = CreateLifecycleFact(
            HistoricalFactType.DefinitiveClosure,
            HistoricalDate.ForDay(2000, 5, 1),
            LifecycleBoundaryMeaning.FirstClosedDay);

        HistoricalSubjectSnapshot snapshot = this.BuildSubject(
            HistoricalInstant.ForDay(2000, 4, 30),
            new[] { closure });

        Assert.Equal(HistoricalOperationalState.KnownOpen, snapshot.OperationalState);
        Assert.Equal(new[] { closure.Id }, snapshot.SupportingFactIds);
    }

    [Fact]
    public void Build_DayBeforeClosureAfterDefinitiveClosure_ReportsConflict()
    {
        HistoricalFact definitiveClosure = CreateLifecycleFact(
            HistoricalFactType.DefinitiveClosure,
            HistoricalDate.ForDay(1999, 5, 1),
            LifecycleBoundaryMeaning.FirstClosedDay);
        HistoricalFact laterClosure = CreateLifecycleFact(
            HistoricalFactType.Closure,
            HistoricalDate.ForDay(2000, 5, 1),
            LifecycleBoundaryMeaning.FirstClosedDay);

        HistoricalSubjectSnapshot snapshot = this.BuildSubject(
            HistoricalInstant.ForDay(2000, 4, 30),
            new[] { definitiveClosure, laterClosure });

        Assert.Equal(HistoricalOperationalState.PossiblyOpen, snapshot.OperationalState);
        Assert.Contains(
            snapshot.Reasons,
            reason => reason.Code == HistoricalSnapshotReasonCode.InconsistentLifecycleSequence
                && reason.FactIds.Contains(laterClosure.Id));
    }

    [Fact]
    public void Build_CoarseLastOperatingBoundaryBeforeVerifiedOpening_RemainsClosed()
    {
        HistoricalFact opening = CreateLifecycleFact(
            HistoricalFactType.Opening,
            HistoricalDate.ForDay(2000, 6, 1),
            LifecycleBoundaryMeaning.FirstOperatingDay);
        HistoricalFact lastOperatingDay = CreateLifecycleFact(
            HistoricalFactType.Closure,
            HistoricalDate.ForYear(2000),
            LifecycleBoundaryMeaning.LastOperatingDay);

        HistoricalSubjectSnapshot snapshot = this.BuildSubject(
            HistoricalInstant.ForDay(2000, 1, 1),
            new[] { opening, lastOperatingDay });

        Assert.Equal(HistoricalOperationalState.KnownClosed, snapshot.OperationalState);
        Assert.Contains(
            snapshot.Reasons,
            reason => reason.Code == HistoricalSnapshotReasonCode.BeforeConfirmedInitialOpening
                && reason.FactIds.Contains(opening.Id));
    }

    [Fact]
    public void Build_ExactLastOperatingBoundaryBeforeVerifiedOpening_ReportsConflict()
    {
        HistoricalFact opening = CreateLifecycleFact(
            HistoricalFactType.Opening,
            HistoricalDate.ForDay(2000, 6, 1),
            LifecycleBoundaryMeaning.FirstOperatingDay);
        HistoricalFact lastOperatingDay = CreateLifecycleFact(
            HistoricalFactType.Closure,
            HistoricalDate.ForDay(2000, 1, 1),
            LifecycleBoundaryMeaning.LastOperatingDay);

        HistoricalSubjectSnapshot snapshot = this.BuildSubject(
            HistoricalInstant.ForDay(2000, 1, 1),
            new[] { opening, lastOperatingDay });

        Assert.Equal(HistoricalOperationalState.PossiblyOpen, snapshot.OperationalState);
        Assert.Contains(
            snapshot.Reasons,
            reason => reason.Code == HistoricalSnapshotReasonCode.InconsistentLifecycleSequence
                && reason.FactIds.Contains(lastOperatingDay.Id));
    }

    [Fact]
    public void Build_InsideCoarseFirstClosedEnvelope_PreservesOpenAndClosedCandidates()
    {
        HistoricalFact closure = CreateLifecycleFact(
            HistoricalFactType.DefinitiveClosure,
            HistoricalDate.ForYear(2000),
            LifecycleBoundaryMeaning.FirstClosedDay);

        HistoricalSubjectSnapshot insideEnvelope = this.BuildSubject(
            HistoricalInstant.ForDay(2000, 6, 1),
            new[] { closure });
        HistoricalSubjectSnapshot atLatestBoundary = this.BuildSubject(
            HistoricalInstant.ForDay(2000, 12, 31),
            new[] { closure });

        Assert.Equal(HistoricalOperationalState.PossiblyOpen, insideEnvelope.OperationalState);
        Assert.Equal(HistoricalOperationalState.KnownClosed, atLatestBoundary.OperationalState);
    }

    [Fact]
    public void Build_CoarseFirstClosedBoundaryBeforeVerifiedOpening_RemainsClosed()
    {
        HistoricalFact opening = CreateLifecycleFact(
            HistoricalFactType.Opening,
            HistoricalDate.ForDay(2000, 6, 1),
            LifecycleBoundaryMeaning.FirstOperatingDay);
        HistoricalFact closure = CreateLifecycleFact(
            HistoricalFactType.DefinitiveClosure,
            HistoricalDate.ForYear(2000),
            LifecycleBoundaryMeaning.FirstClosedDay);

        HistoricalSubjectSnapshot snapshot = this.BuildSubject(
            HistoricalInstant.ForDay(2000, 1, 1),
            new[] { opening, closure });

        Assert.Equal(HistoricalOperationalState.KnownClosed, snapshot.OperationalState);
        Assert.Contains(
            snapshot.Reasons,
            reason => reason.Code == HistoricalSnapshotReasonCode.BeforeConfirmedInitialOpening);
    }

    [Fact]
    public void Build_DayBeforeExactReopening_UsesNegativeClosureEvidence()
    {
        HistoricalFact reopening = CreateLifecycleFact(
            HistoricalFactType.Reopening,
            HistoricalDate.ForDay(2000, 5, 1),
            LifecycleBoundaryMeaning.FirstOperatingDay);

        HistoricalSubjectSnapshot snapshot = this.BuildSubject(
            HistoricalInstant.ForDay(2000, 4, 30),
            new[] { reopening });

        Assert.Equal(HistoricalOperationalState.KnownClosed, snapshot.OperationalState);
        Assert.Equal(new[] { reopening.Id }, snapshot.SupportingFactIds);
    }

    [Fact]
    public void Build_DayBeforeReopeningWhileStillOpen_ReportsConflict()
    {
        HistoricalFact opening = CreateLifecycleFact(
            HistoricalFactType.Opening,
            HistoricalDate.ForDay(1990, 1, 1),
            LifecycleBoundaryMeaning.FirstOperatingDay);
        HistoricalFact reopening = CreateLifecycleFact(
            HistoricalFactType.Reopening,
            HistoricalDate.ForDay(2000, 5, 1),
            LifecycleBoundaryMeaning.FirstOperatingDay);

        HistoricalSubjectSnapshot snapshot = this.BuildSubject(
            HistoricalInstant.ForDay(2000, 4, 30),
            new[] { opening, reopening });

        Assert.Equal(HistoricalOperationalState.PossiblyOpen, snapshot.OperationalState);
        Assert.Contains(
            snapshot.Reasons,
            reason => reason.Code == HistoricalSnapshotReasonCode.InconsistentLifecycleSequence
                && reason.FactIds.Contains(reopening.Id));
    }

    [Fact]
    public void Build_DayBeforeSequencedSameDayClosureAndReopening_RemainsKnownOpen()
    {
        HistoricalFact opening = CreateLifecycleFact(
            HistoricalFactType.Opening,
            HistoricalDate.ForDay(1990, 1, 1),
            LifecycleBoundaryMeaning.FirstOperatingDay);
        HistoricalFact closure = CreateLifecycleFact(
            HistoricalFactType.TemporaryClosure,
            HistoricalDate.ForDay(2000, 5, 1),
            LifecycleBoundaryMeaning.FirstClosedDay,
            sequenceWithinDate: 1);
        HistoricalFact reopening = CreateLifecycleFact(
            HistoricalFactType.Reopening,
            HistoricalDate.ForDay(2000, 5, 1),
            LifecycleBoundaryMeaning.FirstOperatingDay,
            sequenceWithinDate: 2);

        HistoricalSubjectSnapshot snapshot = this.BuildSubject(
            HistoricalInstant.ForDay(2000, 4, 30),
            new[] { opening, closure, reopening });

        Assert.Equal(HistoricalOperationalState.KnownOpen, snapshot.OperationalState);
        Assert.DoesNotContain(
            snapshot.Reasons,
            reason => reason.Code == HistoricalSnapshotReasonCode.InconsistentLifecycleSequence);
    }

    [Fact]
    public void Build_DayBeforeReopeningWithProbableSourcedSameDayClosure_ReturnsKnownOpenWithoutConflict()
    {
        HistoricalFact opening = CreateLifecycleFact(
            HistoricalFactType.Opening,
            HistoricalDate.ForDay(1990, 1, 1),
            LifecycleBoundaryMeaning.FirstOperatingDay);
        HistoricalFact probableClosure = CreateLifecycleFact(
            HistoricalFactType.TemporaryClosure,
            HistoricalDate.ForDay(2000, 5, 1),
            LifecycleBoundaryMeaning.FirstClosedDay,
            state: HistoricalFactState.Probable,
            sequenceWithinDate: 1);
        HistoricalFact reopening = CreateLifecycleFact(
            HistoricalFactType.Reopening,
            HistoricalDate.ForDay(2000, 5, 1),
            LifecycleBoundaryMeaning.FirstOperatingDay,
            sequenceWithinDate: 2);

        HistoricalSubjectSnapshot snapshot = this.BuildSubject(
            HistoricalInstant.ForDay(2000, 4, 30),
            new[] { opening, probableClosure, reopening });

        // The Probable closure is published and sourced, so it counts as
        // certain for period reliability: the sequenced same-day closure and
        // reopening form a known sequence, and the day before stays KnownOpen.
        Assert.Equal(HistoricalOperationalState.KnownOpen, snapshot.OperationalState);
        Assert.DoesNotContain(
            snapshot.Reasons,
            reason => reason.Code == HistoricalSnapshotReasonCode.InconsistentLifecycleSequence);
    }

    [Fact]
    public void Build_WithProbableSourcedOpening_ReturnsKnownOpen()
    {
        HistoricalFact opening = CreateLifecycleFact(
            HistoricalFactType.Opening,
            HistoricalDate.ForDay(1998, 5, 12),
            LifecycleBoundaryMeaning.FirstOperatingDay,
            state: HistoricalFactState.Probable);

        HistoricalSubjectSnapshot snapshot = this.BuildSubject(
            HistoricalInstant.ForDay(1998, 5, 12),
            new[] { opening });

        // The Probable opening is published and sourced, so it counts as
        // certain for period reliability and opens the period as known.
        Assert.Equal(HistoricalOperationalState.KnownOpen, snapshot.OperationalState);
        Assert.DoesNotContain(
            snapshot.Reasons,
            reason => reason.Code == HistoricalSnapshotReasonCode.UncertainEvidence);
    }

    [Fact]
    public void Build_WithProbableRenaming_PreservesPreviousAndNextCandidates()
    {
        HistoricalFact opening = CreateLifecycleFact(
            HistoricalFactType.Opening,
            HistoricalDate.ForDay(1990, 1, 1),
            LifecycleBoundaryMeaning.FirstOperatingDay);
        HistoricalFact renaming = CreateAttributeFact(
            HistoricalDate.ForDay(2000, 5, 1),
            AttributeBoundaryMeaning.FirstDayOfNewValue,
            "Ancien nom",
            "Nouveau nom",
            state: HistoricalFactState.Probable);

        HistoricalAttributeSnapshot attribute = Assert.Single(this.BuildSubject(
            HistoricalInstant.ForDay(2000, 5, 1),
            new[] { opening, renaming }).Attributes);

        Assert.Equal(HistoricalAttributeValueState.Ambiguous, attribute.State);
        Assert.Equal(new[] { "Ancien nom", "Nouveau nom" }, attribute.Candidates);
    }

    [Fact]
    public void Build_WithConflictingSameDayAttributeBoundaries_PreservesBothCurrentCandidates()
    {
        HistoricalFact opening = CreateLifecycleFact(
            HistoricalFactType.Opening,
            HistoricalDate.ForDay(1990, 1, 1),
            LifecycleBoundaryMeaning.FirstOperatingDay);
        HistoricalFact lastDayOfFirstName = CreateAttributeFact(
            HistoricalDate.ForDay(2000, 5, 1),
            AttributeBoundaryMeaning.LastDayOfPreviousValue,
            "Nom A",
            "Nom B");
        HistoricalFact firstDayOfOtherName = CreateAttributeFact(
            HistoricalDate.ForDay(2000, 5, 1),
            AttributeBoundaryMeaning.FirstDayOfNewValue,
            "Nom C",
            "Nom D");

        HistoricalAttributeSnapshot attribute = Assert.Single(this.BuildSubject(
            HistoricalInstant.ForDay(2000, 5, 1),
            new[] { opening, lastDayOfFirstName, firstDayOfOtherName }).Attributes);

        Assert.Equal(HistoricalAttributeValueState.Ambiguous, attribute.State);
        Assert.Equal(new[] { "Nom A", "Nom D" }, attribute.Candidates);
        HistoricalSnapshotReason ambiguity = Assert.Single(
            attribute.Reasons,
            reason => reason.Code == HistoricalSnapshotReasonCode.AmbiguousAttributeOrder);
        Assert.Equal(
            new[] { firstDayOfOtherName.Id, lastDayOfFirstName.Id }.OrderBy(static id => id),
            ambiguity.FactIds);
    }

    [Fact]
    public void Build_WithLaterSequencedLastDayBoundary_PreservesItsCurrentValue()
    {
        HistoricalFact opening = CreateLifecycleFact(
            HistoricalFactType.Opening,
            HistoricalDate.ForDay(1990, 1, 1),
            LifecycleBoundaryMeaning.FirstOperatingDay);
        HistoricalFact firstDay = CreateAttributeFact(
            HistoricalDate.ForDay(2000, 5, 1),
            AttributeBoundaryMeaning.FirstDayOfNewValue,
            "Nom A",
            "Nom B",
            sequenceWithinDate: 1);
        HistoricalFact laterLastDay = CreateAttributeFact(
            HistoricalDate.ForDay(2000, 5, 1),
            AttributeBoundaryMeaning.LastDayOfPreviousValue,
            "Nom C",
            "Nom D",
            sequenceWithinDate: 2);

        HistoricalAttributeSnapshot attribute = Assert.Single(this.BuildSubject(
            HistoricalInstant.ForDay(2000, 5, 1),
            new[] { opening, firstDay, laterLastDay }).Attributes);

        Assert.Equal(HistoricalAttributeValueState.Ambiguous, attribute.State);
        Assert.Equal(new[] { "Nom B", "Nom C" }, attribute.Candidates);
        Assert.Contains(laterLastDay.Id, attribute.SupportingFactIds);
    }

    [Fact]
    public void Build_WithConflictingLastDayEvidenceInOrderedGroups_PreservesBothCandidates()
    {
        HistoricalFact opening = CreateLifecycleFact(
            HistoricalFactType.Opening,
            HistoricalDate.ForDay(1990, 1, 1),
            LifecycleBoundaryMeaning.FirstOperatingDay);
        HistoricalFact earlierRenaming = CreateAttributeFact(
            HistoricalDate.ForDay(1995, 5, 1),
            AttributeBoundaryMeaning.FirstDayOfNewValue,
            "Nom A",
            "Nom B");
        HistoricalFact laterLastDay = CreateAttributeFact(
            HistoricalDate.ForDay(2000, 5, 1),
            AttributeBoundaryMeaning.LastDayOfPreviousValue,
            "Nom C",
            "Nom D");

        HistoricalAttributeSnapshot attribute = Assert.Single(this.BuildSubject(
            HistoricalInstant.ForDay(2000, 5, 1),
            new[] { opening, earlierRenaming, laterLastDay }).Attributes);

        Assert.Equal(HistoricalAttributeValueState.Ambiguous, attribute.State);
        Assert.Equal(new[] { "Nom B", "Nom C" }, attribute.Candidates);
        Assert.Contains(laterLastDay.Id, attribute.SupportingFactIds);
    }

    [Fact]
    public void Build_DayBeforeConflictingFirstDayEvidence_PreservesBothCandidates()
    {
        HistoricalFact opening = CreateLifecycleFact(
            HistoricalFactType.Opening,
            HistoricalDate.ForDay(1990, 1, 1),
            LifecycleBoundaryMeaning.FirstOperatingDay);
        HistoricalFact earlierRenaming = CreateAttributeFact(
            HistoricalDate.ForDay(1995, 5, 1),
            AttributeBoundaryMeaning.FirstDayOfNewValue,
            "Nom A",
            "Nom B");
        HistoricalFact laterFirstDay = CreateAttributeFact(
            HistoricalDate.ForDay(2000, 5, 1),
            AttributeBoundaryMeaning.FirstDayOfNewValue,
            "Nom C",
            "Nom D");

        HistoricalAttributeSnapshot attribute = Assert.Single(this.BuildSubject(
            HistoricalInstant.ForDay(2000, 4, 30),
            new[] { opening, earlierRenaming, laterFirstDay }).Attributes);

        Assert.Equal(HistoricalAttributeValueState.Ambiguous, attribute.State);
        Assert.Equal(new[] { "Nom B", "Nom C" }, attribute.Candidates);
        Assert.Contains(laterFirstDay.Id, attribute.SupportingFactIds);
    }

    [Fact]
    public void Build_OnProbableLastDayBoundary_PreservesCurrentValueUntilNextDay()
    {
        HistoricalFact opening = CreateLifecycleFact(
            HistoricalFactType.Opening,
            HistoricalDate.ForDay(1990, 1, 1),
            LifecycleBoundaryMeaning.FirstOperatingDay);
        HistoricalFact earlierRenaming = CreateAttributeFact(
            HistoricalDate.ForDay(1995, 5, 1),
            AttributeBoundaryMeaning.FirstDayOfNewValue,
            "Nom A",
            "Nom B");
        HistoricalFact probableLastDay = CreateAttributeFact(
            HistoricalDate.ForDay(2000, 5, 1),
            AttributeBoundaryMeaning.LastDayOfPreviousValue,
            "Nom C",
            "Nom D",
            state: HistoricalFactState.Probable);

        HistoricalAttributeSnapshot onBoundary = Assert.Single(this.BuildSubject(
            HistoricalInstant.ForDay(2000, 5, 1),
            new[] { opening, earlierRenaming, probableLastDay }).Attributes);
        HistoricalAttributeSnapshot afterBoundary = Assert.Single(this.BuildSubject(
            HistoricalInstant.ForDay(2000, 5, 2),
            new[] { opening, earlierRenaming, probableLastDay }).Attributes);

        Assert.Equal(new[] { "Nom B", "Nom C" }, onBoundary.Candidates);
        Assert.Equal(new[] { "Nom B", "Nom D" }, afterBoundary.Candidates);
    }

    [Fact]
    public void Build_OnFiniteEdgeOfBeforeQualifiedRenaming_UsesNewValue()
    {
        HistoricalFact opening = CreateLifecycleFact(
            HistoricalFactType.Opening,
            HistoricalDate.ForDay(1990, 1, 1),
            LifecycleBoundaryMeaning.FirstOperatingDay);
        HistoricalFact renaming = CreateAttributeFact(
            HistoricalDate.ForYear(2000, qualifier: DateQualifier.Before),
            AttributeBoundaryMeaning.FirstDayOfNewValue,
            "Nom A",
            "Nom B");

        HistoricalAttributeSnapshot attribute = Assert.Single(this.BuildSubject(
            HistoricalInstant.ForDay(1999, 12, 31),
            new[] { opening, renaming }).Attributes);

        Assert.Equal(HistoricalAttributeValueState.Known, attribute.State);
        Assert.Equal("Nom B", attribute.Value);
    }

    [Fact]
    public void Build_AfterApproximateRenaming_RemainsAmbiguous()
    {
        HistoricalFact opening = CreateLifecycleFact(
            HistoricalFactType.Opening,
            HistoricalDate.ForDay(1990, 1, 1),
            LifecycleBoundaryMeaning.FirstOperatingDay);
        HistoricalFact renaming = CreateAttributeFact(
            HistoricalDate.ForDay(2000, 1, 1, isApproximate: true),
            AttributeBoundaryMeaning.FirstDayOfNewValue,
            "Nom A",
            "Nom B");

        HistoricalAttributeSnapshot attribute = Assert.Single(this.BuildSubject(
            HistoricalInstant.ForDay(2000, 1, 2),
            new[] { opening, renaming }).Attributes);

        Assert.Equal(HistoricalAttributeValueState.Ambiguous, attribute.State);
        Assert.Equal(new[] { "Nom A", "Nom B" }, attribute.Candidates);
    }

    [Fact]
    public void Build_BeforeApproximateRenaming_RemainsAmbiguous()
    {
        HistoricalFact opening = CreateLifecycleFact(
            HistoricalFactType.Opening,
            HistoricalDate.ForDay(1990, 1, 1),
            LifecycleBoundaryMeaning.FirstOperatingDay);
        HistoricalFact renaming = CreateAttributeFact(
            HistoricalDate.ForDay(2000, 1, 1, isApproximate: true),
            AttributeBoundaryMeaning.FirstDayOfNewValue,
            "Nom A",
            "Nom B");

        HistoricalAttributeSnapshot attribute = Assert.Single(this.BuildSubject(
            HistoricalInstant.ForDay(1999, 12, 31),
            new[] { opening, renaming }).Attributes);

        Assert.Equal(HistoricalAttributeValueState.Ambiguous, attribute.State);
        Assert.Equal(new[] { "Nom A", "Nom B" }, attribute.Candidates);
    }

    [Fact]
    public void Build_BeforeEstimatedRenaming_RemainsAmbiguous()
    {
        HistoricalFact opening = CreateLifecycleFact(
            HistoricalFactType.Opening,
            HistoricalDate.ForDay(1990, 1, 1),
            LifecycleBoundaryMeaning.FirstOperatingDay);
        HistoricalFact renaming = CreateAttributeFact(
            HistoricalDate.ForDay(2000, 1, 1),
            AttributeBoundaryMeaning.FirstDayOfNewValue,
            "Nom A",
            "Nom B",
            confidence: PeriodBoundaryConfidence.Estimated);

        HistoricalAttributeSnapshot attribute = Assert.Single(this.BuildSubject(
            HistoricalInstant.ForDay(1999, 12, 31),
            new[] { opening, renaming }).Attributes);

        Assert.Equal(HistoricalAttributeValueState.Ambiguous, attribute.State);
        Assert.Equal(new[] { "Nom A", "Nom B" }, attribute.Candidates);
    }

    [Fact]
    public void Build_WithMalformedInitialAttributePayload_ReportsItsCause()
    {
        HistoricalFact opening = CreateLifecycleFact(
            HistoricalFactType.Opening,
            HistoricalDate.ForDay(1990, 1, 1),
            LifecycleBoundaryMeaning.FirstOperatingDay);
        HistoricalFact malformedRenaming = CreateAttributeFact(
            HistoricalDate.ForDay(2000, 5, 1),
            AttributeBoundaryMeaning.FirstDayOfNewValue,
            "Nom A",
            "Nom B",
            structuredValueOverride: "{}");

        HistoricalAttributeSnapshot attribute = Assert.Single(this.BuildSubject(
            HistoricalInstant.ForDay(1999, 1, 1),
            new[] { opening, malformedRenaming }).Attributes);

        Assert.Equal(HistoricalAttributeValueState.Unknown, attribute.State);
        HistoricalSnapshotReason reason = Assert.Single(
            attribute.Reasons,
            item => item.Code == HistoricalSnapshotReasonCode.InvalidStructuredAttributeValue);
        Assert.Equal(new[] { malformedRenaming.Id }, reason.FactIds);
    }

    [Fact]
    public void Build_WithMissingPreviousAttributeValue_UsesUnexplainedUnknown()
    {
        HistoricalFact opening = CreateLifecycleFact(
            HistoricalFactType.Opening,
            HistoricalDate.ForDay(1990, 1, 1),
            LifecycleBoundaryMeaning.FirstOperatingDay);
        HistoricalFact nextOnlyRenaming = CreateAttributeFact(
            HistoricalDate.ForDay(2000, 5, 1),
            AttributeBoundaryMeaning.FirstDayOfNewValue,
            "Valeur ignorée",
            "Nom B",
            structuredValueOverride: "{\"next\":\"Nom B\"}");

        HistoricalAttributeSnapshot attribute = Assert.Single(this.BuildSubject(
            HistoricalInstant.ForDay(1999, 1, 1),
            new[] { opening, nextOnlyRenaming }).Attributes);

        Assert.Equal(HistoricalAttributeValueState.Unknown, attribute.State);
        Assert.DoesNotContain(
            attribute.Reasons,
            reason => reason.Code == HistoricalSnapshotReasonCode.InvalidStructuredAttributeValue);
    }

    [Fact]
    public void Build_WithMissingPreviousValueOnLastDayBoundary_DoesNotReportInvalidPayload()
    {
        HistoricalFact opening = CreateLifecycleFact(
            HistoricalFactType.Opening,
            HistoricalDate.ForDay(1990, 1, 1),
            LifecycleBoundaryMeaning.FirstOperatingDay);
        HistoricalFact earlierRenaming = CreateAttributeFact(
            HistoricalDate.ForDay(1995, 5, 1),
            AttributeBoundaryMeaning.FirstDayOfNewValue,
            "Nom A",
            "Nom B");
        HistoricalFact nextOnlyLastDay = CreateAttributeFact(
            HistoricalDate.ForDay(2000, 5, 1),
            AttributeBoundaryMeaning.LastDayOfPreviousValue,
            "Valeur ignorée",
            "Nom D",
            structuredValueOverride: "{\"next\":\"Nom D\"}");

        HistoricalAttributeSnapshot attribute = Assert.Single(this.BuildSubject(
            HistoricalInstant.ForDay(2000, 5, 1),
            new[] { opening, earlierRenaming, nextOnlyLastDay }).Attributes);

        Assert.Equal(HistoricalAttributeValueState.Ambiguous, attribute.State);
        Assert.Equal(new[] { "Nom B" }, attribute.Candidates);
        Assert.DoesNotContain(
            attribute.Reasons,
            reason => reason.Code == HistoricalSnapshotReasonCode.InvalidStructuredAttributeValue);
    }

    [Fact]
    public void Build_WithApproximateNominalOrder_PreservesEveryPossibleInitialValue()
    {
        HistoricalFact opening = CreateLifecycleFact(
            HistoricalFactType.Opening,
            HistoricalDate.ForDay(1990, 1, 1),
            LifecycleBoundaryMeaning.FirstOperatingDay);
        HistoricalFact firstRenaming = CreateAttributeFact(
            HistoricalDate.ForDay(2000, 1, 1, isApproximate: true),
            AttributeBoundaryMeaning.FirstDayOfNewValue,
            "Nom A",
            "Nom B");
        HistoricalFact secondRenaming = CreateAttributeFact(
            HistoricalDate.ForDay(2000, 1, 2, isApproximate: true),
            AttributeBoundaryMeaning.FirstDayOfNewValue,
            "Nom C",
            "Nom D");

        HistoricalAttributeSnapshot attribute = Assert.Single(this.BuildSubject(
            HistoricalInstant.ForDay(2000, 1, 3),
            new[] { opening, firstRenaming, secondRenaming }).Attributes);

        Assert.Equal(HistoricalAttributeValueState.Ambiguous, attribute.State);
        Assert.Equal(new[] { "Nom A", "Nom B", "Nom C", "Nom D" }, attribute.Candidates);
    }

    [Fact]
    public void Build_DayBeforeCoarseFirstDayBoundary_DoesNotInventPreviousValue()
    {
        HistoricalFact opening = CreateLifecycleFact(
            HistoricalFactType.Opening,
            HistoricalDate.ForDay(1990, 1, 1),
            LifecycleBoundaryMeaning.FirstOperatingDay);
        HistoricalFact earlierRenaming = CreateAttributeFact(
            HistoricalDate.ForDay(1995, 5, 1),
            AttributeBoundaryMeaning.FirstDayOfNewValue,
            "Nom A",
            "Nom B");
        HistoricalFact coarseRenaming = CreateAttributeFact(
            HistoricalDate.ForYear(2000),
            AttributeBoundaryMeaning.FirstDayOfNewValue,
            "Nom C",
            "Nom D");

        HistoricalAttributeSnapshot attribute = Assert.Single(this.BuildSubject(
            HistoricalInstant.ForDay(1999, 12, 31),
            new[] { opening, earlierRenaming, coarseRenaming }).Attributes);

        Assert.Equal(HistoricalAttributeValueState.Known, attribute.State);
        Assert.Equal("Nom B", attribute.Value);
        Assert.DoesNotContain("Nom C", attribute.Candidates);
    }

    [Fact]
    public void Build_WithUnorderedSameDayTransitions_ReturnsPossiblyOpen()
    {
        HistoricalDate date = HistoricalDate.ForDay(2000, 1, 1);
        HistoricalFact[] facts =
        {
            CreateLifecycleFact(
                HistoricalFactType.Opening,
                date,
                LifecycleBoundaryMeaning.FirstOperatingDay),
            CreateLifecycleFact(
                HistoricalFactType.DefinitiveClosure,
                date,
                LifecycleBoundaryMeaning.FirstClosedDay),
        };

        HistoricalSubjectSnapshot snapshot = this.BuildSubject(
            HistoricalInstant.ForDay(2000, 1, 1),
            facts);

        Assert.Equal(HistoricalOperationalState.PossiblyOpen, snapshot.OperationalState);
        Assert.Contains(
            snapshot.Reasons,
            reason => reason.Code == HistoricalSnapshotReasonCode.AmbiguousTransitionOrder);
    }

    [Fact]
    public void Build_WithSequencedSameDayTransitions_UsesExplicitOrder()
    {
        HistoricalDate date = HistoricalDate.ForDay(2000, 1, 1);
        HistoricalFact[] facts =
        {
            CreateLifecycleFact(
                HistoricalFactType.Opening,
                date,
                LifecycleBoundaryMeaning.FirstOperatingDay,
                sequenceWithinDate: 1),
            CreateLifecycleFact(
                HistoricalFactType.DefinitiveClosure,
                date,
                LifecycleBoundaryMeaning.FirstClosedDay,
                sequenceWithinDate: 2),
        };

        HistoricalSubjectSnapshot snapshot = this.BuildSubject(
            HistoricalInstant.ForDay(2000, 1, 1),
            facts);

        Assert.Equal(HistoricalOperationalState.KnownClosed, snapshot.OperationalState);
        Assert.DoesNotContain(
            snapshot.Reasons,
            reason => reason.Code == HistoricalSnapshotReasonCode.AmbiguousTransitionOrder);
    }

    [Fact]
    public void Build_WhenLatestFactRevisionIsRetracted_ExcludesOlderPublishedRevision()
    {
        HistoricalFact opening = CreateLifecycleFact(
            HistoricalFactType.Opening,
            HistoricalDate.ForDay(1998, 5, 12),
            LifecycleBoundaryMeaning.FirstOperatingDay);
        HistoricalFact retraction = opening.CreateRetraction(RecordedAtUtc.AddMinutes(1));

        HistoricalSubjectSnapshot snapshot = this.BuildSubject(
            HistoricalInstant.ForDay(2000, 1, 1),
            new[] { opening, retraction });

        Assert.Equal(HistoricalOperationalState.Unknown, snapshot.OperationalState);
        Assert.Empty(snapshot.SupportingFactIds);
    }

    [Fact]
    public void Build_ExcludesNarrativeFactFromSupportingFactIds()
    {
        HistoricalFact opening = CreateLifecycleFact(
            HistoricalFactType.Opening,
            HistoricalDate.ForDay(1998, 5, 12),
            LifecycleBoundaryMeaning.FirstOperatingDay);
        HistoricalFact announcement = CreateFact(
            HistoricalFactType.Announcement,
            HistoricalPeriod.Point(HistoricalDate.ForDay(2000, 1, 1)),
            HistoricalFactState.Verified,
            null,
            null,
            null,
            null,
            null);

        HistoricalSubjectSnapshot snapshot = this.BuildSubject(
            HistoricalInstant.ForDay(2001, 1, 1),
            new[] { announcement, opening });

        Assert.Equal(new[] { opening.Id }, snapshot.SupportingFactIds);
    }

    [Fact]
    public void Build_ExcludesFutureLifecycleFactFromCurrentEvidence()
    {
        HistoricalFact opening = CreateLifecycleFact(
            HistoricalFactType.Opening,
            HistoricalDate.ForDay(2000, 1, 1),
            LifecycleBoundaryMeaning.FirstOperatingDay);
        HistoricalFact futureClosure = CreateLifecycleFact(
            HistoricalFactType.DefinitiveClosure,
            HistoricalDate.ForDay(2030, 1, 1),
            LifecycleBoundaryMeaning.FirstClosedDay);

        HistoricalSubjectSnapshot snapshot = this.BuildSubject(
            HistoricalInstant.ForDay(2001, 1, 1),
            new[] { opening, futureClosure });

        Assert.Equal(new[] { opening.Id }, snapshot.SupportingFactIds);
        HistoricalSnapshotReason confirmedActivity = Assert.Single(
            snapshot.Reasons,
            reason => reason.Code == HistoricalSnapshotReasonCode.ConfirmedActivity);
        Assert.Equal(new[] { opening.Id }, confirmedActivity.FactIds);
    }

    [Fact]
    public void Build_ExcludesFutureAttributeFactFromCurrentEvidence()
    {
        HistoricalFact opening = CreateLifecycleFact(
            HistoricalFactType.Opening,
            HistoricalDate.ForDay(1990, 1, 1),
            LifecycleBoundaryMeaning.FirstOperatingDay);
        HistoricalFact firstRenaming = CreateAttributeFact(
            HistoricalDate.ForDay(2000, 1, 1),
            AttributeBoundaryMeaning.FirstDayOfNewValue,
            "Nom A",
            "Nom B");
        HistoricalFact futureRenaming = CreateAttributeFact(
            HistoricalDate.ForDay(2030, 1, 1),
            AttributeBoundaryMeaning.FirstDayOfNewValue,
            "Nom B",
            "Nom C");

        HistoricalSubjectSnapshot snapshot = this.BuildSubject(
            HistoricalInstant.ForDay(2001, 1, 1),
            new[] { opening, firstRenaming, futureRenaming });

        Assert.Equal(
            new[] { opening.Id, firstRenaming.Id }.OrderBy(static id => id),
            snapshot.SupportingFactIds);
        Assert.DoesNotContain(futureRenaming.Id, snapshot.SupportingFactIds);
    }

    [Fact]
    public void Build_OnExactRenamingBoundary_UsesPreviousThenNewName()
    {
        HistoricalFact opening = CreateLifecycleFact(
            HistoricalFactType.Opening,
            HistoricalDate.ForDay(1990, 1, 1),
            LifecycleBoundaryMeaning.FirstOperatingDay);
        HistoricalFact renaming = CreateAttributeFact(
            HistoricalDate.ForDay(2000, 5, 1),
            AttributeBoundaryMeaning.FirstDayOfNewValue,
            "Ancien nom",
            "Nouveau nom");

        HistoricalAttributeSnapshot previous = Assert.Single(this.BuildSubject(
            HistoricalInstant.ForDay(2000, 4, 30),
            new[] { opening, renaming }).Attributes);
        HistoricalAttributeSnapshot current = Assert.Single(this.BuildSubject(
            HistoricalInstant.ForDay(2000, 5, 1),
            new[] { opening, renaming }).Attributes);

        Assert.Equal(HistoricalAttributeValueState.Known, previous.State);
        Assert.Equal("Ancien nom", previous.Value);
        Assert.Equal(HistoricalAttributeValueState.Known, current.State);
        Assert.Equal("Nouveau nom", current.Value);
    }

    [Fact]
    public void Build_InsidePartialRenamingBoundary_ReturnsBothCandidates()
    {
        HistoricalFact opening = CreateLifecycleFact(
            HistoricalFactType.Opening,
            HistoricalDate.ForDay(1990, 1, 1),
            LifecycleBoundaryMeaning.FirstOperatingDay);
        HistoricalFact renaming = CreateAttributeFact(
            HistoricalDate.ForYear(2000),
            AttributeBoundaryMeaning.FirstDayOfNewValue,
            "Ancien nom",
            "Nouveau nom");

        HistoricalAttributeSnapshot attribute = Assert.Single(this.BuildSubject(
            HistoricalInstant.ForDay(2000, 6, 1),
            new[] { opening, renaming }).Attributes);

        Assert.Equal(HistoricalAttributeValueState.Ambiguous, attribute.State);
        Assert.Equal(new[] { "Ancien nom", "Nouveau nom" }, attribute.Candidates);
        Assert.Contains(
            attribute.Reasons,
            reason => reason.Code == HistoricalSnapshotReasonCode.PartialAttributeBoundary);
    }

    [Fact]
    public void Build_OnEarliestCoarseLastPreviousDay_KeepsPreviousValue()
    {
        HistoricalFact opening = CreateLifecycleFact(
            HistoricalFactType.Opening,
            HistoricalDate.ForDay(1990, 1, 1),
            LifecycleBoundaryMeaning.FirstOperatingDay);
        HistoricalFact renaming = CreateAttributeFact(
            HistoricalDate.ForYear(2000),
            AttributeBoundaryMeaning.LastDayOfPreviousValue,
            "Ancien nom",
            "Nouveau nom");

        HistoricalAttributeSnapshot attribute = Assert.Single(this.BuildSubject(
            HistoricalInstant.ForDay(2000, 1, 1),
            new[] { opening, renaming }).Attributes);

        Assert.Equal(HistoricalAttributeValueState.Known, attribute.State);
        Assert.Equal("Ancien nom", attribute.Value);
    }

    [Fact]
    public void Build_BeforeVerifiedOpenEndedRenaming_KeepsPreviousValue()
    {
        HistoricalFact opening = CreateLifecycleFact(
            HistoricalFactType.Opening,
            HistoricalDate.ForDay(1990, 1, 1),
            LifecycleBoundaryMeaning.FirstOperatingDay);
        HistoricalFact renaming = CreateAttributeFact(
            HistoricalDate.ForYear(2000, qualifier: DateQualifier.After),
            AttributeBoundaryMeaning.FirstDayOfNewValue,
            "Ancien nom",
            "Nouveau nom");

        HistoricalAttributeSnapshot attribute = Assert.Single(this.BuildSubject(
            HistoricalInstant.ForDay(2000, 6, 1),
            new[] { opening, renaming }).Attributes);

        Assert.Equal(HistoricalAttributeValueState.Known, attribute.State);
        Assert.Equal("Ancien nom", attribute.Value);
    }

    [Fact]
    public void Build_WithLargeRequiredAttributeGroup_DoesNotRetainPreGroupValue()
    {
        HistoricalDate date = HistoricalDate.ForDay(2000, 1, 1);
        HistoricalFact opening = CreateLifecycleFact(
            HistoricalFactType.Opening,
            HistoricalDate.ForDay(1990, 1, 1),
            LifecycleBoundaryMeaning.FirstOperatingDay);
        HistoricalFact[] renamings = Enumerable.Range(1, 11)
            .Select(index => CreateAttributeFact(
                date,
                AttributeBoundaryMeaning.FirstDayOfNewValue,
                "Valeur initiale",
                $"Nom {index:D2}"))
            .ToArray();

        HistoricalAttributeSnapshot attribute = Assert.Single(this.BuildSubject(
            HistoricalInstant.ForDay(2000, 1, 2),
            renamings.Append(opening).ToArray()).Attributes);

        Assert.Equal(HistoricalAttributeValueState.Ambiguous, attribute.State);
        Assert.Equal(11, attribute.Candidates.Count);
        Assert.DoesNotContain("Valeur initiale", attribute.Candidates);
    }

    [Fact]
    public void Build_WithConnectedOverlapGroup_PreservesDefinitePairwiseOrder()
    {
        HistoricalFact opening = CreateLifecycleFact(
            HistoricalFactType.Opening,
            HistoricalDate.ForDay(1990, 1, 1),
            LifecycleBoundaryMeaning.FirstOperatingDay);
        HistoricalFact broadRenaming = CreateAttributeFact(
            HistoricalDate.ForYear(2000),
            AttributeBoundaryMeaning.FirstDayOfNewValue,
            "Nom initial",
            "Nom annuel");
        HistoricalFact februaryRenaming = CreateAttributeFact(
            HistoricalDate.ForDay(2000, 2, 1),
            AttributeBoundaryMeaning.FirstDayOfNewValue,
            "Nom initial",
            "Nom février");
        HistoricalFact novemberRenaming = CreateAttributeFact(
            HistoricalDate.ForDay(2000, 11, 1),
            AttributeBoundaryMeaning.FirstDayOfNewValue,
            "Nom février",
            "Nom novembre");

        HistoricalAttributeSnapshot attribute = Assert.Single(this.BuildSubject(
            HistoricalInstant.ForDay(2001, 1, 1),
            new[] { opening, broadRenaming, februaryRenaming, novemberRenaming }).Attributes);

        Assert.Equal(HistoricalAttributeValueState.Ambiguous, attribute.State);
        Assert.Equal(new[] { "Nom annuel", "Nom novembre" }, attribute.Candidates);
        Assert.DoesNotContain("Nom février", attribute.Candidates);
    }

    [Fact]
    public void Build_BeforeSequencedSameDayRenamings_UsesFirstPreviousValue()
    {
        HistoricalFact opening = CreateLifecycleFact(
            HistoricalFactType.Opening,
            HistoricalDate.ForDay(1990, 1, 1),
            LifecycleBoundaryMeaning.FirstOperatingDay);
        HistoricalFact firstRenaming = CreateAttributeFact(
            HistoricalDate.ForDay(2000, 5, 1),
            AttributeBoundaryMeaning.FirstDayOfNewValue,
            "Nom A",
            "Nom B",
            sequenceWithinDate: 1,
            id: Guid.Parse("ffffffff-ffff-ffff-ffff-ffffffffffff"));
        HistoricalFact secondRenaming = CreateAttributeFact(
            HistoricalDate.ForDay(2000, 5, 1),
            AttributeBoundaryMeaning.FirstDayOfNewValue,
            "Nom B",
            "Nom C",
            sequenceWithinDate: 2,
            id: Guid.Parse("00000000-0000-0000-0000-000000000001"));

        HistoricalAttributeSnapshot attribute = Assert.Single(this.BuildSubject(
            HistoricalInstant.ForDay(2000, 4, 30),
            new[] { opening, secondRenaming, firstRenaming }).Attributes);

        Assert.Equal(HistoricalAttributeValueState.Known, attribute.State);
        Assert.Equal("Nom A", attribute.Value);
    }

    [Fact]
    public void Build_BeforeUnsequencedSameDayRenamings_PreservesPreviousCandidates()
    {
        HistoricalFact opening = CreateLifecycleFact(
            HistoricalFactType.Opening,
            HistoricalDate.ForDay(1990, 1, 1),
            LifecycleBoundaryMeaning.FirstOperatingDay);
        HistoricalFact firstRenaming = CreateAttributeFact(
            HistoricalDate.ForDay(2000, 5, 1),
            AttributeBoundaryMeaning.FirstDayOfNewValue,
            "Ancien A",
            "Nouveau A",
            id: Guid.Parse("ffffffff-ffff-ffff-ffff-ffffffffffff"));
        HistoricalFact secondRenaming = CreateAttributeFact(
            HistoricalDate.ForDay(2000, 5, 1),
            AttributeBoundaryMeaning.FirstDayOfNewValue,
            "Ancien B",
            "Nouveau B",
            id: Guid.Parse("00000000-0000-0000-0000-000000000001"));

        HistoricalAttributeSnapshot attribute = Assert.Single(this.BuildSubject(
            HistoricalInstant.ForDay(2000, 4, 30),
            new[] { opening, secondRenaming, firstRenaming }).Attributes);

        Assert.Equal(HistoricalAttributeValueState.Ambiguous, attribute.State);
        Assert.Equal(new[] { "Ancien A", "Ancien B" }, attribute.Candidates);
    }

    [Fact]
    public void Build_WithBroadAndSequencedSameDayRenamings_PreservesSourcedOrder()
    {
        HistoricalFact opening = CreateLifecycleFact(
            HistoricalFactType.Opening,
            HistoricalDate.ForDay(1990, 1, 1),
            LifecycleBoundaryMeaning.FirstOperatingDay);
        HistoricalFact broadRenaming = CreateAttributeFact(
            HistoricalDate.ForYear(2000),
            AttributeBoundaryMeaning.FirstDayOfNewValue,
            "Nom initial",
            "Nom annuel");
        HistoricalFact firstRenaming = CreateAttributeFact(
            HistoricalDate.ForDay(2000, 5, 1),
            AttributeBoundaryMeaning.FirstDayOfNewValue,
            "Nom initial",
            "Nom B",
            sequenceWithinDate: 1);
        HistoricalFact secondRenaming = CreateAttributeFact(
            HistoricalDate.ForDay(2000, 5, 1),
            AttributeBoundaryMeaning.FirstDayOfNewValue,
            "Nom B",
            "Nom C",
            sequenceWithinDate: 2);

        HistoricalAttributeSnapshot attribute = Assert.Single(this.BuildSubject(
            HistoricalInstant.ForDay(2001, 1, 1),
            new[] { opening, broadRenaming, secondRenaming, firstRenaming }).Attributes);

        Assert.Equal(HistoricalAttributeValueState.Ambiguous, attribute.State);
        Assert.Equal(new[] { "Nom C", "Nom annuel" }, attribute.Candidates);
        Assert.DoesNotContain("Nom B", attribute.Candidates);
    }

    [Fact]
    public void Build_WithBroadAndMixedSameDayBoundaries_PreservesSourcedOrder()
    {
        HistoricalFact opening = CreateLifecycleFact(
            HistoricalFactType.Opening,
            HistoricalDate.ForDay(1990, 1, 1),
            LifecycleBoundaryMeaning.FirstOperatingDay);
        HistoricalFact broadRenaming = CreateAttributeFact(
            HistoricalDate.ForYear(2000),
            AttributeBoundaryMeaning.FirstDayOfNewValue,
            "Nom initial",
            "Nom annuel");
        HistoricalFact lastDayOfOldName = CreateAttributeFact(
            HistoricalDate.ForDay(2000, 5, 1),
            AttributeBoundaryMeaning.LastDayOfPreviousValue,
            "Nom A",
            "Nom B",
            sequenceWithinDate: 1);
        HistoricalFact firstDayOfNewName = CreateAttributeFact(
            HistoricalDate.ForDay(2000, 5, 1),
            AttributeBoundaryMeaning.FirstDayOfNewValue,
            "Nom B",
            "Nom C",
            sequenceWithinDate: 2);

        HistoricalAttributeSnapshot attribute = Assert.Single(this.BuildSubject(
            HistoricalInstant.ForDay(2000, 5, 1),
            new[] { opening, broadRenaming, firstDayOfNewName, lastDayOfOldName }).Attributes);

        Assert.Equal(HistoricalAttributeValueState.Ambiguous, attribute.State);
        Assert.Equal(new[] { "Nom C", "Nom annuel" }, attribute.Candidates);
        Assert.DoesNotContain("Nom A", attribute.Candidates);
    }

    [Fact]
    public void Build_WithLargeConnectedAttributeGroup_ExcludesValuesWithRequiredSuccessors()
    {
        HistoricalFact opening = CreateLifecycleFact(
            HistoricalFactType.Opening,
            HistoricalDate.ForDay(1990, 1, 1),
            LifecycleBoundaryMeaning.FirstOperatingDay);
        HistoricalFact broadRenaming = CreateAttributeFact(
            HistoricalDate.ForYear(2000),
            AttributeBoundaryMeaning.FirstDayOfNewValue,
            "Nom initial",
            "Nom annuel");
        HistoricalFact[] exactRenamings = Enumerable.Range(1, 10)
            .Select(index => CreateAttributeFact(
                HistoricalDate.ForDay(2000, index, 1),
                AttributeBoundaryMeaning.FirstDayOfNewValue,
                index == 1 ? "Nom initial" : $"Nom {index - 1:D2}",
                $"Nom {index:D2}"))
            .ToArray();

        HistoricalAttributeSnapshot attribute = Assert.Single(this.BuildSubject(
            HistoricalInstant.ForDay(2001, 1, 1),
            exactRenamings.Append(opening).Append(broadRenaming).ToArray()).Attributes);

        Assert.Equal(HistoricalAttributeValueState.Ambiguous, attribute.State);
        Assert.Equal(new[] { "Nom 10", "Nom annuel" }, attribute.Candidates);
        Assert.DoesNotContain("Nom 01", attribute.Candidates);
    }

    [Fact]
    public void Build_WithEightCoarseAttributeTransitions_UsesBoundedConservativeReduction()
    {
        HistoricalFact opening = CreateLifecycleFact(
            HistoricalFactType.Opening,
            HistoricalDate.ForDay(1990, 1, 1),
            LifecycleBoundaryMeaning.FirstOperatingDay);
        HistoricalFact[] renamings = Enumerable.Range(1, 8)
            .Select(index => CreateAttributeFact(
                HistoricalDate.ForYear(2000),
                AttributeBoundaryMeaning.FirstDayOfNewValue,
                "Nom initial",
                $"Nom {index:D2}"))
            .ToArray();

        HistoricalAttributeSnapshot attribute = Assert.Single(this.BuildSubject(
            HistoricalInstant.ForYear(2000),
            renamings.Append(opening).ToArray()).Attributes);

        Assert.Equal(HistoricalAttributeValueState.Ambiguous, attribute.State);
        Assert.Equal(9, attribute.Candidates.Count);
        Assert.Contains("Nom initial", attribute.Candidates);
    }

    [Fact]
    public void Build_WithLargeConnectedLifecycleGroup_ExcludesStatesWithRequiredSuccessors()
    {
        HistoricalFact broadOpening = CreateLifecycleFact(
            HistoricalFactType.Opening,
            HistoricalDate.ForYear(2000),
            LifecycleBoundaryMeaning.FirstOperatingDay);
        HistoricalFact closure = CreateLifecycleFact(
            HistoricalFactType.Closure,
            HistoricalDate.ForDay(2000, 1, 1),
            LifecycleBoundaryMeaning.FirstClosedDay);
        HistoricalFact[] reopenings = Enumerable.Range(2, 9)
            .Select(month => CreateLifecycleFact(
                HistoricalFactType.Reopening,
                HistoricalDate.ForDay(2000, month, 1),
                LifecycleBoundaryMeaning.FirstOperatingDay))
            .ToArray();

        HistoricalSubjectSnapshot snapshot = this.BuildSubject(
            HistoricalInstant.ForDay(2001, 1, 1),
            reopenings.Append(closure).Append(broadOpening).ToArray());

        Assert.Equal(HistoricalOperationalState.KnownOpen, snapshot.OperationalState);
    }

    [Fact]
    public void Build_IgnoresFutureDuplicateOpeningInCurrentDiagnostics()
    {
        HistoricalFact opening = CreateLifecycleFact(
            HistoricalFactType.Opening,
            HistoricalDate.ForDay(2000, 1, 1),
            LifecycleBoundaryMeaning.FirstOperatingDay);
        HistoricalFact futureOpening = CreateLifecycleFact(
            HistoricalFactType.Opening,
            HistoricalDate.ForDay(2030, 1, 1),
            LifecycleBoundaryMeaning.FirstOperatingDay);

        HistoricalSubjectSnapshot snapshot = this.BuildSubject(
            HistoricalInstant.ForDay(2001, 1, 1),
            new[] { opening, futureOpening });

        Assert.Equal(HistoricalOperationalState.KnownOpen, snapshot.OperationalState);
        Assert.DoesNotContain(
            snapshot.Reasons,
            reason => reason.Code == HistoricalSnapshotReasonCode.InconsistentLifecycleSequence);
    }

    [Fact]
    public void Build_WithSequencedSameDayReopening_BoundsTemporaryClosure()
    {
        HistoricalFact opening = CreateLifecycleFact(
            HistoricalFactType.Opening,
            HistoricalDate.ForDay(2000, 1, 1),
            LifecycleBoundaryMeaning.FirstOperatingDay);
        HistoricalFact closure = CreateLifecycleFact(
            HistoricalFactType.TemporaryClosure,
            HistoricalDate.ForDay(2005, 6, 1),
            LifecycleBoundaryMeaning.FirstClosedDay,
            sequenceWithinDate: 1);
        HistoricalFact reopening = CreateLifecycleFact(
            HistoricalFactType.Reopening,
            HistoricalDate.ForDay(2005, 6, 1),
            LifecycleBoundaryMeaning.FirstOperatingDay,
            sequenceWithinDate: 2);

        HistoricalSubjectSnapshot snapshot = this.BuildSubject(
            HistoricalInstant.ForDay(2005, 6, 2),
            new[] { opening, closure, reopening });

        Assert.Equal(HistoricalOperationalState.KnownOpen, snapshot.OperationalState);
        Assert.DoesNotContain(
            snapshot.Reasons,
            reason => reason.Code == HistoricalSnapshotReasonCode.UnboundedTemporaryClosure);
    }

    [Fact]
    public void Build_WithLargeRequiredLifecycleGroup_DoesNotRetainPreGroupState()
    {
        HistoricalDate date = HistoricalDate.ForDay(2000, 1, 1);
        HistoricalFact[] openings = Enumerable.Range(1, 11)
            .Select(_ => CreateLifecycleFact(
                HistoricalFactType.Opening,
                date,
                LifecycleBoundaryMeaning.FirstOperatingDay))
            .ToArray();

        HistoricalSubjectSnapshot snapshot = this.BuildSubject(
            HistoricalInstant.ForDay(2000, 1, 2),
            openings);

        Assert.Equal(HistoricalOperationalState.KnownOpen, snapshot.OperationalState);
    }

    [Fact]
    public void Build_ReportsReliablePartialAndUndatedPeriodCoverage()
    {
        HistoricalSubject reliableSubject = CreateSubject("reliable", "Sujet fiable");
        HistoricalSubject partialSubject = CreateSubject("partial", "Sujet partiel");
        HistoricalSubject undatedSubject = CreateSubject("undated", "Sujet sans date");
        HistoricalFact reliableOpening = CreateLifecycleFact(
            HistoricalFactType.Opening,
            HistoricalDate.ForDay(1990, 1, 1),
            LifecycleBoundaryMeaning.FirstOperatingDay,
            subject: reliableSubject);
        HistoricalFact partialOpening = CreateLifecycleFact(
            HistoricalFactType.Opening,
            HistoricalDate.ForDay(2000, 1, 1, isApproximate: true),
            LifecycleBoundaryMeaning.FirstOperatingDay,
            subject: partialSubject);

        ParkHistoricalSnapshot snapshot = this.builder.Build(
            "park-1",
            HistoricalInstant.ForDay(1999, 12, 31),
            new[] { undatedSubject, partialSubject, reliableSubject },
            new[] { partialOpening, reliableOpening });

        Assert.Equal(3, snapshot.Coverage.TotalSubjectCount);
        Assert.Equal(1, snapshot.Coverage.ReliablePeriodSubjectCount);
        Assert.Equal(1, snapshot.Coverage.PartialPeriodSubjectCount);
        Assert.Equal(1, snapshot.Coverage.UndatedSubjectCount);
        Assert.Equal(HistoricalCoverageStatus.Partial, snapshot.Coverage.Status);
        HistoricalAmbiguity undatedAmbiguity = Assert.Single(
            snapshot.Ambiguities,
            ambiguity => ambiguity.Subject.Id == undatedSubject.Id
                && ambiguity.Code == HistoricalSnapshotReasonCode.NoEligibleLifecycleFact);
        Assert.Empty(undatedAmbiguity.FactIds);
        HistoricalAmbiguity uncertainAmbiguity = Assert.Single(
            snapshot.Ambiguities,
            ambiguity => ambiguity.Subject.Id == partialSubject.Id
                && ambiguity.Code == HistoricalSnapshotReasonCode.UncertainEvidence);
        Assert.Equal(new[] { partialOpening.Id }, uncertainAmbiguity.FactIds);
    }

    [Fact]
    public void Build_ReportsHistoricalNameAndZoneCoverageForParkItems()
    {
        HistoricalSubject documentedSubject = CreateSubject("documented", "Sujet documenté");
        HistoricalSubject missingSubject = CreateSubject("missing", "Sujet incomplet");
        HistoricalSubject zoneSubject = CreateSubject(
            "zone-1",
            "Zone exemple",
            HistoricalSubjectType.ParkZone);
        HistoricalFact[] facts =
        {
            CreateLifecycleFact(
                HistoricalFactType.Opening,
                HistoricalDate.ForDay(1990, 1, 1),
                LifecycleBoundaryMeaning.FirstOperatingDay,
                subject: documentedSubject),
            CreateLifecycleFact(
                HistoricalFactType.Opening,
                HistoricalDate.ForDay(1990, 1, 1),
                LifecycleBoundaryMeaning.FirstOperatingDay,
                subject: missingSubject),
            CreateLifecycleFact(
                HistoricalFactType.Opening,
                HistoricalDate.ForDay(1990, 1, 1),
                LifecycleBoundaryMeaning.FirstOperatingDay,
                subject: zoneSubject),
            CreateAttributeFact(
                HistoricalDate.ForDay(1995, 1, 1),
                AttributeBoundaryMeaning.FirstDayOfNewValue,
                "Ancien nom",
                "Nouveau nom",
                subject: documentedSubject),
            CreateAttributeFact(
                HistoricalDate.ForDay(1995, 1, 1),
                AttributeBoundaryMeaning.FirstDayOfNewValue,
                "Ancien nom de zone",
                "Nouveau nom de zone",
                subject: zoneSubject),
            CreateAttributeFact(
                HistoricalDate.ForDay(1995, 1, 2),
                AttributeBoundaryMeaning.FirstDayOfNewValue,
                "Ancienne zone",
                "Nouvelle zone",
                type: HistoricalFactType.ZoneMove,
                kind: HistoricalAttributeKind.Zone,
                subject: documentedSubject),
        };

        ParkHistoricalSnapshot snapshot = this.builder.Build(
            "park-1",
            HistoricalInstant.ForDay(2000, 1, 1),
            new[] { documentedSubject, missingSubject, zoneSubject },
            facts);

        Assert.Equal(2, snapshot.Coverage.NameCoverage.DocumentedSubjectCount);
        Assert.Equal(3, snapshot.Coverage.NameCoverage.ApplicableSubjectCount);
        Assert.Equal(66.7m, snapshot.Coverage.NameCoverage.Percentage);
        Assert.Equal(1, snapshot.Coverage.ZoneCoverage.DocumentedSubjectCount);
        Assert.Equal(2, snapshot.Coverage.ZoneCoverage.ApplicableSubjectCount);
        Assert.Equal(50m, snapshot.Coverage.ZoneCoverage.Percentage);
        Assert.Equal(HistoricalCoverageStatus.Substantial, snapshot.Coverage.Status);
    }

    [Fact]
    public void Build_WithoutZoneSubject_TreatsZoneCoverageAsNotApplicable()
    {
        HistoricalSubject documentedSubject = CreateSubject("documented", "Sujet documenté");
        HistoricalSubject missingSubject = CreateSubject("missing", "Sujet incomplet");
        HistoricalFact[] facts =
        {
            CreateLifecycleFact(
                HistoricalFactType.Opening,
                HistoricalDate.ForDay(1990, 1, 1),
                LifecycleBoundaryMeaning.FirstOperatingDay,
                subject: documentedSubject),
            CreateLifecycleFact(
                HistoricalFactType.Opening,
                HistoricalDate.ForDay(1990, 1, 1),
                LifecycleBoundaryMeaning.FirstOperatingDay,
                subject: missingSubject),
            CreateAttributeFact(
                HistoricalDate.ForDay(1995, 1, 1),
                AttributeBoundaryMeaning.FirstDayOfNewValue,
                "Ancien nom",
                "Nouveau nom",
                subject: documentedSubject),
        };

        ParkHistoricalSnapshot snapshot = this.builder.Build(
            "park-1",
            HistoricalInstant.ForDay(2000, 1, 1),
            new[] { documentedSubject, missingSubject },
            facts);

        Assert.Equal(0, snapshot.Coverage.ZoneCoverage.DocumentedSubjectCount);
        Assert.Equal(0, snapshot.Coverage.ZoneCoverage.ApplicableSubjectCount);
        Assert.Equal(100m, snapshot.Coverage.ZoneCoverage.Percentage);
        Assert.Equal(1, snapshot.Coverage.NameCoverage.DocumentedSubjectCount);
        Assert.Equal(2, snapshot.Coverage.NameCoverage.ApplicableSubjectCount);
        Assert.Equal(HistoricalCoverageStatus.Substantial, snapshot.Coverage.Status);
    }

    [Fact]
    public void Build_WithZoneSubjectButNoZoneMove_RemainsPartial()
    {
        HistoricalSubject firstSubject = CreateSubject(
            "first",
            "Premier sujet",
            parkItemClassification: "Attraction");
        HistoricalSubject secondSubject = CreateSubject(
            "second",
            "Second sujet",
            parkItemClassification: "Attraction");
        HistoricalSubject zoneSubject = CreateSubject(
            "zone-1",
            "Zone exemple",
            HistoricalSubjectType.ParkZone);
        HistoricalFact[] facts =
        {
            CreateLifecycleFact(
                HistoricalFactType.Opening,
                HistoricalDate.ForDay(1990, 1, 1),
                LifecycleBoundaryMeaning.FirstOperatingDay,
                subject: firstSubject),
            CreateLifecycleFact(
                HistoricalFactType.Opening,
                HistoricalDate.ForDay(1990, 1, 1),
                LifecycleBoundaryMeaning.FirstOperatingDay,
                subject: secondSubject),
            CreateLifecycleFact(
                HistoricalFactType.Opening,
                HistoricalDate.ForDay(1990, 1, 1),
                LifecycleBoundaryMeaning.FirstOperatingDay,
                subject: zoneSubject),
            CreateAttributeFact(
                HistoricalDate.ForDay(1995, 1, 1),
                AttributeBoundaryMeaning.FirstDayOfNewValue,
                "Ancien nom",
                "Nouveau nom",
                subject: firstSubject),
            CreateAttributeFact(
                HistoricalDate.ForDay(1995, 1, 1),
                AttributeBoundaryMeaning.FirstDayOfNewValue,
                "Ancien nom",
                "Nouveau nom",
                subject: secondSubject),
            CreateAttributeFact(
                HistoricalDate.ForDay(1995, 1, 1),
                AttributeBoundaryMeaning.FirstDayOfNewValue,
                "Ancien nom de zone",
                "Nouveau nom de zone",
                subject: zoneSubject),
        };

        ParkHistoricalSnapshot snapshot = this.builder.Build(
            "park-1",
            HistoricalInstant.ForDay(2000, 1, 1),
            new[] { firstSubject, secondSubject, zoneSubject },
            facts);

        Assert.Equal(0, snapshot.Coverage.ZoneCoverage.DocumentedSubjectCount);
        Assert.Equal(2, snapshot.Coverage.ZoneCoverage.ApplicableSubjectCount);
        Assert.Equal(0m, snapshot.Coverage.ZoneCoverage.Percentage);
        Assert.Equal(3, snapshot.Coverage.NameCoverage.DocumentedSubjectCount);
        Assert.Equal(3, snapshot.Coverage.NameCoverage.ApplicableSubjectCount);
        Assert.Equal(HistoricalCoverageStatus.Partial, snapshot.Coverage.Status);
    }

    [Fact]
    public void Build_WithUndatedServicesAndDatedAttractions_ReachesSubstantial()
    {
        HistoricalSubject documentedAttraction = CreateSubject(
            "attraction-1",
            "Attraction documentée",
            parkItemClassification: "Attraction");
        HistoricalSubject plainAttraction = CreateSubject(
            "attraction-2",
            "Attraction sans renommage",
            parkItemClassification: "Attraction");
        HistoricalSubject serviceSubject = CreateSubject(
            "service-1",
            "Toilettes",
            parkItemClassification: "Service");
        HistoricalSubject restaurantSubject = CreateSubject(
            "restaurant-1",
            "Crêperie",
            parkItemClassification: "Restaurant");
        HistoricalFact[] facts =
        {
            CreateLifecycleFact(
                HistoricalFactType.Opening,
                HistoricalDate.ForDay(1990, 1, 1),
                LifecycleBoundaryMeaning.FirstOperatingDay,
                subject: documentedAttraction),
            CreateLifecycleFact(
                HistoricalFactType.Opening,
                HistoricalDate.ForDay(1990, 1, 1),
                LifecycleBoundaryMeaning.FirstOperatingDay,
                subject: plainAttraction),
            CreateAttributeFact(
                HistoricalDate.ForDay(1995, 1, 1),
                AttributeBoundaryMeaning.FirstDayOfNewValue,
                "Ancien nom",
                "Nouveau nom",
                subject: documentedAttraction),
        };

        ParkHistoricalSnapshot snapshot = this.builder.Build(
            "park-1",
            HistoricalInstant.ForDay(2000, 1, 1),
            new[] { documentedAttraction, plainAttraction, serviceSubject, restaurantSubject },
            facts);

        Assert.Equal(4, snapshot.Subjects.Count);
        Assert.Equal(2, snapshot.Coverage.TotalSubjectCount);
        Assert.Equal(2, snapshot.Coverage.ReliablePeriodSubjectCount);
        Assert.Equal(0, snapshot.Coverage.UndatedSubjectCount);
        Assert.Equal(1, snapshot.Coverage.NameCoverage.DocumentedSubjectCount);
        Assert.Equal(2, snapshot.Coverage.NameCoverage.ApplicableSubjectCount);
        Assert.Equal(0, snapshot.Coverage.ZoneCoverage.ApplicableSubjectCount);
        Assert.Equal(HistoricalCoverageStatus.Substantial, snapshot.Coverage.Status);
    }

    [Fact]
    public void Build_DatedOrUndatedServices_DoNotChangeCoverage()
    {
        HistoricalSubject documentedAttraction = CreateSubject(
            "attraction-1",
            "Attraction documentée",
            parkItemClassification: "Attraction");
        HistoricalSubject plainAttraction = CreateSubject(
            "attraction-2",
            "Attraction sans renommage",
            parkItemClassification: "Attraction");
        HistoricalSubject serviceSubject = CreateSubject(
            "service-1",
            "Toilettes",
            parkItemClassification: "Service");
        HistoricalSubject shopSubject = CreateSubject(
            "shop-1",
            "Boutique",
            parkItemClassification: "Shop");
        HistoricalFact[] attractionFacts =
        {
            CreateLifecycleFact(
                HistoricalFactType.Opening,
                HistoricalDate.ForDay(1990, 1, 1),
                LifecycleBoundaryMeaning.FirstOperatingDay,
                subject: documentedAttraction),
            CreateLifecycleFact(
                HistoricalFactType.Opening,
                HistoricalDate.ForDay(1990, 1, 1),
                LifecycleBoundaryMeaning.FirstOperatingDay,
                subject: plainAttraction),
            CreateAttributeFact(
                HistoricalDate.ForDay(1995, 1, 1),
                AttributeBoundaryMeaning.FirstDayOfNewValue,
                "Ancien nom",
                "Nouveau nom",
                subject: documentedAttraction),
        };
        HistoricalSubject[] subjects =
        {
            documentedAttraction,
            plainAttraction,
            serviceSubject,
            shopSubject,
        };

        ParkHistoricalSnapshot undatedServicesSnapshot = this.builder.Build(
            "park-1",
            HistoricalInstant.ForDay(2000, 1, 1),
            subjects,
            attractionFacts);
        HistoricalFact[] serviceFacts =
        {
            CreateLifecycleFact(
                HistoricalFactType.Opening,
                HistoricalDate.ForDay(1990, 1, 1),
                LifecycleBoundaryMeaning.FirstOperatingDay,
                subject: serviceSubject),
            CreateLifecycleFact(
                HistoricalFactType.Opening,
                HistoricalDate.ForDay(1990, 1, 1),
                LifecycleBoundaryMeaning.FirstOperatingDay,
                subject: shopSubject),
            CreateAttributeFact(
                HistoricalDate.ForDay(1995, 1, 1),
                AttributeBoundaryMeaning.FirstDayOfNewValue,
                "Ancien nom",
                "Nouveau nom",
                subject: serviceSubject),
            CreateAttributeFact(
                HistoricalDate.ForDay(1995, 1, 1),
                AttributeBoundaryMeaning.FirstDayOfNewValue,
                "Ancien nom",
                "Nouveau nom",
                subject: shopSubject),
        };
        ParkHistoricalSnapshot datedServicesSnapshot = this.builder.Build(
            "park-1",
            HistoricalInstant.ForDay(2000, 1, 1),
            subjects,
            attractionFacts.Concat(serviceFacts).ToArray());

        Assert.Equal(2, undatedServicesSnapshot.Coverage.TotalSubjectCount);
        Assert.Equal(
            undatedServicesSnapshot.Coverage.TotalSubjectCount,
            datedServicesSnapshot.Coverage.TotalSubjectCount);
        Assert.Equal(
            undatedServicesSnapshot.Coverage.ReliablePeriodSubjectCount,
            datedServicesSnapshot.Coverage.ReliablePeriodSubjectCount);
        Assert.Equal(
            undatedServicesSnapshot.Coverage.PartialPeriodSubjectCount,
            datedServicesSnapshot.Coverage.PartialPeriodSubjectCount);
        Assert.Equal(
            undatedServicesSnapshot.Coverage.UndatedSubjectCount,
            datedServicesSnapshot.Coverage.UndatedSubjectCount);
        Assert.Equal(
            undatedServicesSnapshot.Coverage.NameCoverage.DocumentedSubjectCount,
            datedServicesSnapshot.Coverage.NameCoverage.DocumentedSubjectCount);
        Assert.Equal(
            undatedServicesSnapshot.Coverage.NameCoverage.ApplicableSubjectCount,
            datedServicesSnapshot.Coverage.NameCoverage.ApplicableSubjectCount);
        Assert.Equal(
            undatedServicesSnapshot.Coverage.ZoneCoverage.DocumentedSubjectCount,
            datedServicesSnapshot.Coverage.ZoneCoverage.DocumentedSubjectCount);
        Assert.Equal(
            undatedServicesSnapshot.Coverage.ZoneCoverage.ApplicableSubjectCount,
            datedServicesSnapshot.Coverage.ZoneCoverage.ApplicableSubjectCount);
        Assert.Equal(
            undatedServicesSnapshot.Coverage.Status,
            datedServicesSnapshot.Coverage.Status);
    }

    [Fact]
    public void Build_WithoutAnyRenaming_CountsCurrentNamesAsDocumented()
    {
        HistoricalSubject parkSubject = CreateSubject(
            "park-1",
            "Parc exemple",
            HistoricalSubjectType.Park,
            currentName: "Parc exemple");
        HistoricalSubject attractionSubject = CreateSubject(
            "attraction-1",
            "Attraction exemple",
            parkItemClassification: "Attraction",
            currentName: "Attraction exemple");
        HistoricalFact[] facts =
        {
            CreateLifecycleFact(
                HistoricalFactType.Opening,
                HistoricalDate.ForDay(1990, 1, 1),
                LifecycleBoundaryMeaning.FirstOperatingDay,
                subject: parkSubject),
            CreateLifecycleFact(
                HistoricalFactType.Opening,
                HistoricalDate.ForYear(2000),
                LifecycleBoundaryMeaning.FirstOperatingDay,
                subject: attractionSubject),
        };

        ParkHistoricalSnapshot snapshot = this.builder.Build(
            "park-1",
            HistoricalInstant.ForYear(2000),
            new[] { parkSubject, attractionSubject },
            facts);

        Assert.Equal(2, snapshot.Coverage.NameCoverage.DocumentedSubjectCount);
        Assert.Equal(2, snapshot.Coverage.NameCoverage.ApplicableSubjectCount);
        Assert.Equal(100m, snapshot.Coverage.NameCoverage.Percentage);
        Assert.Equal(HistoricalCoverageStatus.Substantial, snapshot.Coverage.Status);
    }

    [Fact]
    public void Build_WithProbableSourcedOpenings_CountsPeriodsAsReliable()
    {
        HistoricalSubject parkSubject = CreateSubject(
            "park-1",
            "Parc exemple",
            HistoricalSubjectType.Park,
            currentName: "Parc exemple");
        HistoricalSubject attractionSubject = CreateSubject(
            "attraction-1",
            "Attraction exemple",
            parkItemClassification: "Attraction",
            currentName: "Attraction exemple");
        HistoricalFact[] facts =
        {
            CreateLifecycleFact(
                HistoricalFactType.Opening,
                HistoricalDate.ForDay(1990, 1, 1),
                LifecycleBoundaryMeaning.FirstOperatingDay,
                HistoricalFactState.Probable,
                subject: parkSubject),
            CreateLifecycleFact(
                HistoricalFactType.Opening,
                HistoricalDate.ForYear(2000),
                LifecycleBoundaryMeaning.FirstOperatingDay,
                HistoricalFactState.Probable,
                subject: attractionSubject),
        };

        ParkHistoricalSnapshot snapshot = this.builder.Build(
            "park-1",
            HistoricalInstant.ForYear(2000),
            new[] { parkSubject, attractionSubject },
            facts);

        HistoricalSubjectSnapshot attractionSnapshot = Assert.Single(
            snapshot.Subjects,
            subject => subject.Subject.Id == "attraction-1");
        Assert.Equal(
            HistoricalOperationalState.KnownOpen,
            attractionSnapshot.OperationalState);
        Assert.Equal(1, snapshot.Coverage.ReliablePeriodSubjectCount);
        Assert.Equal(HistoricalCoverageStatus.Substantial, snapshot.Coverage.Status);
    }

    [Fact]
    public void Build_WithDraftProbableOpening_KeepsPeriodUncertain()
    {
        HistoricalSubject attractionSubject = CreateSubject(
            "attraction-1",
            "Attraction exemple",
            parkItemClassification: "Attraction",
            currentName: "Attraction exemple");
        HistoricalFact[] facts =
        {
            CreateLifecycleFact(
                HistoricalFactType.Opening,
                HistoricalDate.ForYear(2000),
                LifecycleBoundaryMeaning.FirstOperatingDay,
                HistoricalFactState.Probable,
                subject: attractionSubject,
                draft: true),
        };

        ParkHistoricalSnapshot snapshot = this.builder.Build(
            "park-1",
            HistoricalInstant.ForYear(2000),
            new[] { attractionSubject },
            facts);

        HistoricalSubjectSnapshot attractionSnapshot = Assert.Single(snapshot.Subjects);
        Assert.Equal(
            HistoricalOperationalState.Unknown,
            attractionSnapshot.OperationalState);
        Assert.Equal(0, snapshot.Coverage.ReliablePeriodSubjectCount);
        Assert.Equal(HistoricalCoverageStatus.Partial, snapshot.Coverage.Status);
    }

    [Fact]
    public void Build_WithMixedRenamingEvidence_AppliesNameRulePerSubject()
    {
        HistoricalSubject renamedDocumented = CreateSubject(
            "renamed-documented",
            "Sujet renommé documenté",
            parkItemClassification: "Attraction",
            currentName: "Nom actuel");
        HistoricalSubject renamedUnresolved = CreateSubject(
            "renamed-unresolved",
            "Sujet renommé incertain",
            parkItemClassification: "Attraction",
            currentName: "Nom actuel incertain");
        HistoricalSubject neverRenamed = CreateSubject(
            "never-renamed",
            "Sujet jamais renommé",
            parkItemClassification: "Attraction",
            currentName: "Nom jamais changé");
        HistoricalSubject unknownCurrentName = CreateSubject(
            "unknown-current-name",
            "Sujet reconstruit",
            parkItemClassification: "Attraction");
        HistoricalFact[] facts =
        {
            CreateLifecycleFact(
                HistoricalFactType.Opening,
                HistoricalDate.ForDay(1990, 1, 1),
                LifecycleBoundaryMeaning.FirstOperatingDay,
                subject: renamedDocumented),
            CreateLifecycleFact(
                HistoricalFactType.Opening,
                HistoricalDate.ForDay(1990, 1, 1),
                LifecycleBoundaryMeaning.FirstOperatingDay,
                subject: renamedUnresolved),
            CreateLifecycleFact(
                HistoricalFactType.Opening,
                HistoricalDate.ForDay(1990, 1, 1),
                LifecycleBoundaryMeaning.FirstOperatingDay,
                subject: neverRenamed),
            CreateLifecycleFact(
                HistoricalFactType.Opening,
                HistoricalDate.ForDay(1990, 1, 1),
                LifecycleBoundaryMeaning.FirstOperatingDay,
                subject: unknownCurrentName),
            CreateAttributeFact(
                HistoricalDate.ForDay(1995, 1, 1),
                AttributeBoundaryMeaning.FirstDayOfNewValue,
                "Ancien nom",
                "Nom actuel",
                subject: renamedDocumented),
            CreateAttributeFact(
                HistoricalDate.ForDay(1995, 1, 1),
                AttributeBoundaryMeaning.FirstDayOfNewValue,
                "Ancien nom incertain",
                "Nom actuel incertain",
                state: HistoricalFactState.Probable,
                subject: renamedUnresolved),
        };

        ParkHistoricalSnapshot snapshot = this.builder.Build(
            "park-1",
            HistoricalInstant.ForDay(2000, 1, 1),
            new[]
            {
                renamedDocumented,
                renamedUnresolved,
                neverRenamed,
                unknownCurrentName,
            },
            facts);

        // renamedDocumented counts through its resolved renaming,
        // neverRenamed counts through its current name, renamedUnresolved
        // stays undocumented despite its current name because its renaming
        // does not resolve, and unknownCurrentName has neither a renaming
        // nor a known current name.
        Assert.Equal(2, snapshot.Coverage.NameCoverage.DocumentedSubjectCount);
        Assert.Equal(4, snapshot.Coverage.NameCoverage.ApplicableSubjectCount);
        Assert.Equal(50m, snapshot.Coverage.NameCoverage.Percentage);
    }

    [Fact]
    public void Build_WithCompleteReliableCoverage_ReturnsHighConfidence()
    {
        HistoricalFact opening = CreateLifecycleFact(
            HistoricalFactType.Opening,
            HistoricalDate.ForDay(1990, 1, 1),
            LifecycleBoundaryMeaning.FirstOperatingDay);
        HistoricalFact name = CreateAttributeFact(
            HistoricalDate.ForDay(1995, 1, 1),
            AttributeBoundaryMeaning.FirstDayOfNewValue,
            "Ancien nom",
            "Nouveau nom");
        HistoricalFact zone = CreateAttributeFact(
            HistoricalDate.ForDay(1995, 1, 2),
            AttributeBoundaryMeaning.FirstDayOfNewValue,
            "Ancienne zone",
            "Nouvelle zone",
            type: HistoricalFactType.ZoneMove,
            kind: HistoricalAttributeKind.Zone);

        ParkHistoricalSnapshot snapshot = this.builder.Build(
            "park-1",
            HistoricalInstant.ForDay(2000, 1, 1),
            new[] { Subject },
            new[] { opening, name, zone });

        Assert.Equal(HistoricalCoverageStatus.HighConfidence, snapshot.Coverage.Status);
        Assert.Empty(snapshot.Ambiguities);
        Assert.Equal(RecordedAtUtc.AddMinutes(-2), snapshot.Coverage.LastReviewedAtUtc);
        Assert.Equal("hist-snapshot-v2", snapshot.MethodologyVersion);
    }

    [Fact]
    public void Build_WithProbableAttributeChange_ExposesStructuredAmbiguity()
    {
        HistoricalFact opening = CreateLifecycleFact(
            HistoricalFactType.Opening,
            HistoricalDate.ForDay(1990, 1, 1),
            LifecycleBoundaryMeaning.FirstOperatingDay);
        HistoricalFact renaming = CreateAttributeFact(
            HistoricalDate.ForDay(2000, 1, 1),
            AttributeBoundaryMeaning.FirstDayOfNewValue,
            "Ancien nom",
            "Nouveau nom",
            state: HistoricalFactState.Probable);

        ParkHistoricalSnapshot snapshot = this.builder.Build(
            "park-1",
            HistoricalInstant.ForDay(2001, 1, 1),
            new[] { Subject },
            new[] { opening, renaming });

        HistoricalAmbiguity ambiguity = Assert.Single(
            snapshot.Ambiguities,
            item => item.Code == HistoricalSnapshotReasonCode.UncertainEvidence
                && item.AttributeKind == HistoricalAttributeKind.Name);
        Assert.Single(snapshot.Ambiguities);
        Assert.Equal(1, snapshot.Coverage.ReliablePeriodSubjectCount);
        Assert.Equal(0, snapshot.Coverage.PartialPeriodSubjectCount);
        Assert.Equal(Subject, ambiguity.Subject);
        Assert.Equal(new[] { renaming.Id }, ambiguity.FactIds);
    }

    [Fact]
    public void Build_WithoutSubjects_ReturnsPartialEmptyCoverage()
    {
        ParkHistoricalSnapshot snapshot = this.builder.Build(
            "park-1",
            HistoricalInstant.ForDay(2000, 1, 1),
            Array.Empty<HistoricalSubject>(),
            Array.Empty<HistoricalFact>());

        Assert.Equal(HistoricalCoverageStatus.Partial, snapshot.Coverage.Status);
        Assert.Equal(0, snapshot.Coverage.TotalSubjectCount);
        Assert.Null(snapshot.Coverage.LastReviewedAtUtc);
        Assert.Empty(snapshot.Ambiguities);
    }

    [Fact]
    public void Build_WhenDisplayedNameCoverageRoundsUpToThreshold_RemainsPartial()
    {
        HistoricalSubject[] subjects = Enumerable.Range(1, 1001)
            .Select(index => CreateSubject(
                string.Concat("park-", index),
                string.Concat("Parc ", index),
                HistoricalSubjectType.Park))
            .ToArray();
        HistoricalFact[] openings = subjects
            .Select(subject => CreateLifecycleFact(
                HistoricalFactType.Opening,
                HistoricalDate.ForDay(1990, 1, 1),
                LifecycleBoundaryMeaning.FirstOperatingDay,
                subject: subject))
            .ToArray();
        HistoricalFact[] names = subjects
            .Take(500)
            .Select(subject => CreateAttributeFact(
                HistoricalDate.ForDay(1995, 1, 1),
                AttributeBoundaryMeaning.FirstDayOfNewValue,
                "Ancien nom",
                "Nouveau nom",
                subject: subject))
            .ToArray();

        ParkHistoricalSnapshot snapshot = this.builder.Build(
            "park-1",
            HistoricalInstant.ForDay(2000, 1, 1),
            subjects,
            openings.Concat(names).ToArray());

        Assert.Equal(50m, snapshot.Coverage.NameCoverage.Percentage);
        Assert.Equal(HistoricalCoverageStatus.Partial, snapshot.Coverage.Status);
    }

    [Fact]
    public void Build_WithSameInputs_IsDeterministicAndSorted()
    {
        HistoricalFact opening = CreateLifecycleFact(
            HistoricalFactType.Opening,
            HistoricalDate.ForDay(1998, 5, 12),
            LifecycleBoundaryMeaning.FirstOperatingDay);
        HistoricalFact renaming = CreateAttributeFact(
            HistoricalDate.ForDay(2000, 5, 1),
            AttributeBoundaryMeaning.FirstDayOfNewValue,
            "Ancien nom",
            "Nouveau nom");
        HistoricalInstant instant = HistoricalInstant.ForDay(2001, 1, 1);

        ParkHistoricalSnapshot first = this.builder.Build(
            "park-1",
            instant,
            new[] { Subject },
            new[] { renaming, opening });
        ParkHistoricalSnapshot second = this.builder.Build(
            "park-1",
            instant,
            new[] { Subject },
            new[] { opening, renaming });

        HistoricalSubjectSnapshot firstSubject = Assert.Single(first.Subjects);
        HistoricalSubjectSnapshot secondSubject = Assert.Single(second.Subjects);
        Assert.Equal(first.MethodologyVersion, second.MethodologyVersion);
        Assert.Equal(first.Coverage, second.Coverage);
        Assert.Equal(firstSubject.OperationalState, secondSubject.OperationalState);
        Assert.Equal(firstSubject.PresenceExtent, secondSubject.PresenceExtent);
        Assert.Equal(firstSubject.ConfirmedPresenceIntervals, secondSubject.ConfirmedPresenceIntervals);
        Assert.Equal(firstSubject.SupportingFactIds, secondSubject.SupportingFactIds);
        Assert.Equal(
            firstSubject.Attributes.Select(static attribute => (attribute.Kind, attribute.State, attribute.Value)),
            secondSubject.Attributes.Select(static attribute => (attribute.Kind, attribute.State, attribute.Value)));
    }

    [Fact]
    public void Build_AtMaximumSupportedDate_DoesNotOverflowCalendar()
    {
        HistoricalFact opening = CreateLifecycleFact(
            HistoricalFactType.Opening,
            HistoricalDate.ForDay(9999, 12, 31),
            LifecycleBoundaryMeaning.FirstOperatingDay);

        HistoricalSubjectSnapshot snapshot = this.BuildSubject(
            HistoricalInstant.ForDay(9999, 12, 31),
            new[] { opening });

        Assert.Equal(HistoricalOperationalState.KnownOpen, snapshot.OperationalState);
    }

    private HistoricalSubjectSnapshot BuildSubject(
        HistoricalInstant instant,
        IReadOnlyCollection<HistoricalFact> facts)
    {
        ParkHistoricalSnapshot snapshot = this.builder.Build(
            "park-1",
            instant,
            new[] { Subject },
            facts);
        return Assert.Single(snapshot.Subjects);
    }

    private static HistoricalSubject CreateSubject(
        string id,
        string label,
        HistoricalSubjectType type = HistoricalSubjectType.ParkItem,
        string? parkItemClassification = null,
        string? currentName = null)
    {
        return new HistoricalSubject(
            type,
            id,
            label,
            HistoricalSubjectPublicationPolicy.FollowCurrentSubject,
            null,
            parkItemClassification,
            currentName);
    }

    private static HistoricalFact CreateLifecycleFact(
        HistoricalFactType type,
        HistoricalDate date,
        LifecycleBoundaryMeaning boundaryMeaning,
        HistoricalFactState state = HistoricalFactState.Verified,
        int? sequenceWithinDate = null,
        PeriodBoundaryConfidence confidence = PeriodBoundaryConfidence.Confirmed,
        HistoricalSubject? subject = null,
        bool draft = false)
    {
        HistoricalPeriod period = HistoricalPeriod.Point(date, confidence);
        return CreateFact(
            type,
            period,
            state,
            boundaryMeaning,
            null,
            null,
            sequenceWithinDate,
            null,
            subject: subject,
            draft: draft);
    }

    private static HistoricalFact CreateAttributeFact(
        HistoricalDate date,
        AttributeBoundaryMeaning boundaryMeaning,
        string previousValue,
        string nextValue,
        int? sequenceWithinDate = null,
        Guid? id = null,
        HistoricalFactState state = HistoricalFactState.Verified,
        string? structuredValueOverride = null,
        PeriodBoundaryConfidence confidence = PeriodBoundaryConfidence.Confirmed,
        HistoricalFactType type = HistoricalFactType.Renaming,
        HistoricalAttributeKind kind = HistoricalAttributeKind.Name,
        HistoricalSubject? subject = null)
    {
        string structuredValue = structuredValueOverride ?? string.Concat(
            "{\"previous\":\"",
            previousValue,
            "\",\"next\":\"",
            nextValue,
            "\"}");
        return CreateFact(
            type,
            HistoricalPeriod.Point(date, confidence),
            state,
            null,
            kind,
            boundaryMeaning,
            sequenceWithinDate,
            structuredValue,
            id,
            subject);
    }

    private static HistoricalFact CreateFact(
        HistoricalFactType type,
        HistoricalPeriod period,
        HistoricalFactState state,
        LifecycleBoundaryMeaning? lifecycleBoundaryMeaning,
        HistoricalAttributeKind? attributeKind,
        AttributeBoundaryMeaning? attributeBoundaryMeaning,
        int? sequenceWithinDate,
        string? structuredValue,
        Guid? id = null,
        HistoricalSubject? subject = null,
        bool draft = false)
    {
        HistoricalSubject resolvedSubject = subject ?? Subject;
        return new HistoricalFact(
            id ?? Guid.NewGuid(),
            resolvedSubject,
            type,
            period,
            state,
            HistoricalImportance.Major,
            draft
                ? HistoricalEditorialWorkflowState.Draft
                : HistoricalEditorialWorkflowState.Published,
            draft
                ? HistoricalPublicationState.Draft
                : HistoricalPublicationState.Published,
            state == HistoricalFactState.Verified
                ? Array.Empty<HistoricalLocalizedText>()
                : CreateCompleteExplanations(),
            lifecycleBoundaryMeaning,
            attributeKind,
            attributeBoundaryMeaning,
            sequenceWithinDate,
            new[]
            {
                CreateSourceReference(
                    resolvedSubject,
                    type,
                    period,
                    lifecycleBoundaryMeaning,
                    attributeKind,
                    attributeBoundaryMeaning,
                    sequenceWithinDate,
                    structuredValue),
            },
            structuredValue,
            null,
            null,
            state == HistoricalFactState.Verified ? RecordedAtUtc.AddMinutes(-2) : null,
            draft ? null : RecordedAtUtc.AddMinutes(-1),
            draft ? null : ParkHistoricalSnapshotBuilder.CurrentMethodologyVersion,
            2,
            1,
            RecordedAtUtc);
    }

    private static HistoricalSourceRevisionReference CreateSourceReference(
        HistoricalSubject subject,
        HistoricalFactType type,
        HistoricalPeriod period,
        LifecycleBoundaryMeaning? lifecycleBoundaryMeaning,
        HistoricalAttributeKind? attributeKind,
        AttributeBoundaryMeaning? attributeBoundaryMeaning,
        int? sequenceWithinDate,
        string? structuredValue)
    {
        List<HistoricalSourceScope> scopes = new List<HistoricalSourceScope>
        {
            HistoricalSourceScope.SubjectIdentity,
            HistoricalSourceScope.HistoricalLabel,
            HistoricalSourceScope.FactType,
            HistoricalSourceScope.Period,
        };
        if (sequenceWithinDate.HasValue)
        {
            scopes.Add(HistoricalSourceScope.SequenceWithinDate);
        }

        if (structuredValue is not null)
        {
            scopes.Add(HistoricalSourceScope.StructuredValue);
        }

        return new HistoricalSourceRevisionReference(
            Guid.NewGuid(),
            1,
            subject.Type,
            subject.Id,
            type,
            period,
            HistoricalEvidencePosition.Supports,
            scopes,
            subject.HistoricalLabel,
            structuredValue,
            sequenceWithinDate,
            null,
            null,
            lifecycleBoundaryMeaning,
            attributeKind,
            attributeBoundaryMeaning);
    }

    private static IReadOnlyCollection<HistoricalLocalizedText> CreateCompleteExplanations()
    {
        return HistoricalLocalizationPolicy.SupportedLanguageCodes
            .Select(static languageCode => new HistoricalLocalizedText(
                languageCode,
                "The date remains uncertain."))
            .ToArray();
    }
}
