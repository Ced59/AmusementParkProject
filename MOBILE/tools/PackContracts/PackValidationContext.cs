using System;
using System.Collections.Generic;

namespace Apf.Mobile.PackContracts;

/// <summary>Local policy for a new immutable revision. The caller must obtain these values
/// independently of the untrusted envelope; sequence/revocations are scoped to park/locale/tier.
/// A trustworthy clock is required. This is not a local rollback/read permission.
/// </summary>
public sealed record PackValidationContext(
    string ParkId, string Locale, string Tier, string Platform, string AppVersion,
    DateTimeOffset NowUtc, bool ClockTrusted, IReadOnlySet<string> Capabilities,
    long LastAcceptedSequence, IReadOnlySet<string> RevokedRevisionIds);
