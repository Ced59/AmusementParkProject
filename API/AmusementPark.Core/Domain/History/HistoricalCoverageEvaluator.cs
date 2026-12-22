namespace AmusementPark.Core.Domain.History;

internal sealed class HistoricalCoverageEvaluator
{
    private const decimal MinimumSubstantialReliablePeriodPercentage = 50m;
    private const decimal MinimumSubstantialDatedPeriodPercentage = 75m;
    private const decimal MinimumSubstantialFieldPercentage = 50m;

    internal HistoricalCoverage Evaluate(
        IReadOnlyCollection<HistoricalSubjectSnapshot> subjects,
        IReadOnlyCollection<HistoricalFact> eligibleFacts,
        IReadOnlyCollection<HistoricalAmbiguity> ambiguities)
    {
        ArgumentNullException.ThrowIfNull(subjects);
        ArgumentNullException.ThrowIfNull(eligibleFacts);
        ArgumentNullException.ThrowIfNull(ambiguities);
        // Coverage measures how well the park's attractions are documented.
        // Park items known to be non-attractions (restaurants, shops, services
        // and other non-attraction categories) carry no documented-history
        // expectation: they stay in the snapshot but never count towards
        // coverage, neither as documented nor as missing subjects.
        HistoricalSubjectSnapshot[] coverageSubjects = subjects
            .Where(static subject => CountsTowardsCoverage(subject))
            .ToArray();
        int undatedSubjectCount = coverageSubjects.Count(HasNoEligibleLifecycleFact);
        int reliablePeriodSubjectCount = coverageSubjects.Count(IsReliablePeriod);
        int partialPeriodSubjectCount = coverageSubjects.Length
            - reliablePeriodSubjectCount
            - undatedSubjectCount;
        HistoricalFieldCoverage nameCoverage = BuildNameCoverage(coverageSubjects);
        // The zone field only applies when the evaluated scope contains at least
        // one zone subject. A park without zones in scope has no zone to document:
        // the field is not applicable and must not block the coverage status.
        bool hasZoneSubject = subjects.Any(
            static subject => subject.Subject.Type == HistoricalSubjectType.ParkZone);
        HistoricalFieldCoverage zoneCoverage = BuildFieldCoverage(
            coverageSubjects,
            HistoricalAttributeKind.Zone,
            subject => hasZoneSubject
                && subject.Subject.Type == HistoricalSubjectType.ParkItem);
        HashSet<(HistoricalSubjectType Type, string Id)> subjectKeys = coverageSubjects
            .Select(static subject => (subject.Subject.Type, subject.Subject.Id))
            .ToHashSet();
        DateTime? lastReviewedAtUtc = eligibleFacts
            .Where(fact => subjectKeys.Contains((fact.Subject.Type, fact.Subject.Id)))
            .Where(static fact => fact.VerifiedAtUtc.HasValue)
            .Select(static fact => fact.VerifiedAtUtc)
            .Max();
        HistoricalCoverageStatus status = ResolveStatus(
            coverageSubjects.Length,
            reliablePeriodSubjectCount,
            partialPeriodSubjectCount,
            undatedSubjectCount,
            nameCoverage,
            zoneCoverage,
            ambiguities.Count);

        return new HistoricalCoverage(
            coverageSubjects.Length,
            reliablePeriodSubjectCount,
            partialPeriodSubjectCount,
            undatedSubjectCount,
            nameCoverage,
            zoneCoverage,
            lastReviewedAtUtc,
            status);
    }

    private static bool CountsTowardsCoverage(HistoricalSubjectSnapshot subject)
    {
        if (subject.Subject.Type != HistoricalSubjectType.ParkItem)
        {
            return true;
        }

        string? classification = subject.Subject.ParkItemClassification;
        return classification is null
            || HistoricalParkItemClassificationPolicy.IsAttractionClassification(classification);
    }

    private static bool HasNoEligibleLifecycleFact(HistoricalSubjectSnapshot subject)
    {
        return subject.Reasons.Any(static reason =>
            reason.Code == HistoricalSnapshotReasonCode.NoEligibleLifecycleFact);
    }

    private static bool IsReliablePeriod(HistoricalSubjectSnapshot subject)
    {
        if (HasNoEligibleLifecycleFact(subject)
            || subject.OperationalState is not (HistoricalOperationalState.KnownOpen
                or HistoricalOperationalState.KnownClosed))
        {
            return false;
        }

        return !subject.Reasons.Any(reason => reason.Code is (
                HistoricalSnapshotReasonCode.PartialLifecycleBoundary
                or HistoricalSnapshotReasonCode.UncertainEvidence
                or HistoricalSnapshotReasonCode.AmbiguousTransitionOrder
                or HistoricalSnapshotReasonCode.InconsistentLifecycleSequence
                or HistoricalSnapshotReasonCode.UnboundedTemporaryClosure
                or HistoricalSnapshotReasonCode.UnclassifiedClosure)
            && HasUnattributedLifecycleCause(subject, reason));
    }

    private static HistoricalFieldCoverage BuildNameCoverage(
        IReadOnlyCollection<HistoricalSubjectSnapshot> subjects)
    {
        int documentedSubjectCount = subjects.Count(IsNameDocumented);
        return new HistoricalFieldCoverage(
            documentedSubjectCount,
            subjects.Count);
    }

    private static bool IsNameDocumented(HistoricalSubjectSnapshot subject)
    {
        HistoricalAttributeSnapshot? nameAttribute = subject.Attributes.FirstOrDefault(
            static attribute => attribute.Kind == HistoricalAttributeKind.Name);
        if (nameAttribute is not null)
        {
            // The subject has eligible renaming facts: the name is documented
            // only when those facts resolve it, exactly as before.
            return nameAttribute.State == HistoricalAttributeValueState.Known;
        }

        // The subject has no eligible renaming fact: its name has never
        // changed, so the absence of a renaming is itself the information and
        // the current name counts as documented. A subject whose current name
        // is unknown (rebuilt from canonical facts or persistence, or a
        // current entity without a name) stays undocumented.
        return subject.Subject.CurrentName is not null;
    }

    private static HistoricalFieldCoverage BuildFieldCoverage(
        IReadOnlyCollection<HistoricalSubjectSnapshot> subjects,
        HistoricalAttributeKind kind,
        Func<HistoricalSubjectSnapshot, bool> isApplicable)
    {
        HistoricalSubjectSnapshot[] applicableSubjects = subjects
            .Where(isApplicable)
            .ToArray();
        int documentedSubjectCount = applicableSubjects.Count(subject => subject.Attributes.Any(
            attribute => attribute.Kind == kind
                && attribute.State == HistoricalAttributeValueState.Known));
        return new HistoricalFieldCoverage(
            documentedSubjectCount,
            applicableSubjects.Length);
    }

    private static HistoricalCoverageStatus ResolveStatus(
        int totalSubjectCount,
        int reliablePeriodSubjectCount,
        int partialPeriodSubjectCount,
        int undatedSubjectCount,
        HistoricalFieldCoverage nameCoverage,
        HistoricalFieldCoverage zoneCoverage,
        int ambiguityCount)
    {
        if (totalSubjectCount > 0
            && reliablePeriodSubjectCount == totalSubjectCount
            && nameCoverage.IsComplete
            && zoneCoverage.IsComplete
            && ambiguityCount == 0)
        {
            return HistoricalCoverageStatus.HighConfidence;
        }

        if (totalSubjectCount == 0)
        {
            return HistoricalCoverageStatus.Partial;
        }

        decimal reliablePeriodPercentage = Percentage(reliablePeriodSubjectCount, totalSubjectCount);
        decimal datedPeriodPercentage = Percentage(
            reliablePeriodSubjectCount + partialPeriodSubjectCount,
            totalSubjectCount);
        bool fieldsAreSubstantial = MeetsMinimumFieldCoverage(
                nameCoverage,
                MinimumSubstantialFieldPercentage)
            && MeetsMinimumFieldCoverage(
                zoneCoverage,
                MinimumSubstantialFieldPercentage);
        return reliablePeriodPercentage >= MinimumSubstantialReliablePeriodPercentage
            && datedPeriodPercentage >= MinimumSubstantialDatedPeriodPercentage
            && fieldsAreSubstantial
            && undatedSubjectCount < totalSubjectCount
                ? HistoricalCoverageStatus.Substantial
                : HistoricalCoverageStatus.Partial;
    }

    private static decimal Percentage(int numerator, int denominator)
    {
        return 100m * numerator / denominator;
    }

    private static bool MeetsMinimumFieldCoverage(
        HistoricalFieldCoverage coverage,
        decimal minimumPercentage)
    {
        return coverage.ApplicableSubjectCount == 0
            || 100m * coverage.DocumentedSubjectCount
                >= minimumPercentage * coverage.ApplicableSubjectCount;
    }

    private static bool HasUnattributedLifecycleCause(
        HistoricalSubjectSnapshot subject,
        HistoricalSnapshotReason reason)
    {
        HistoricalSnapshotReason[] attributedReasons = subject.Attributes
            .SelectMany(static attribute => attribute.Reasons)
            .Where(attributeReason => attributeReason.Code == reason.Code)
            .ToArray();
        if (reason.FactIds.Count == 0)
        {
            return attributedReasons.Length == 0;
        }

        HashSet<Guid> attributedFactIds = attributedReasons
            .SelectMany(static attributeReason => attributeReason.FactIds)
            .ToHashSet();
        return reason.FactIds.Any(factId => !attributedFactIds.Contains(factId));
    }

}
