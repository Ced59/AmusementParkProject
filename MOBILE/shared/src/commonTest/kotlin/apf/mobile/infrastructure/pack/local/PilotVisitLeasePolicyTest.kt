package apf.mobile.infrastructure.pack.local

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.time.Instant

class PilotVisitLeasePolicyTest {
    private val identity = LocalPackIdentity("fixture-park", "r2", 2, "fr", "essential",
        "a".repeat(64), "2027-06-01T00:00:00Z")
    private val fingerprint = "b".repeat(64)
    private val lease = PilotVisitLease(identity, fingerprint, "2026-12-16T12:00:00Z",
        identity.expiresUtc, 7, "2026-12-20T12:00:00Z")

    private fun refusal(wall: String, candidate: PilotVisitLease? = lease,
                        active: LocalPackIdentity? = identity, revoked: Boolean = false,
                        known: Set<String> = emptySet(), key: String? = fingerprint,
                        anchored: String? = null) =
        PilotVisitLeasePolicy.refusal(candidate, active, revoked, known, key, Instant.parse(wall),
            anchored?.let(Instant::parse))

    @Test fun readableOfflineLongAfterIssueAndRestart() {
        // No freshness input exists on this path: weeks later still readable.
        assertNull(refusal("2027-01-15T09:00:00Z"))
        assertNull(refusal("2027-05-31T23:59:59Z"))
    }

    @Test fun expiryBoundaryIsRefused() {
        assertEquals(PilotLeaseRefusal.EXPIRED, refusal("2027-06-01T00:00:00Z"))
        assertEquals(PilotLeaseRefusal.EXPIRED, refusal("2027-07-01T00:00:00Z"))
    }

    @Test fun wallClockRollbackNeverLowersLeaseNow() {
        // Wall clock moved back after lastSeen: leaseNow stays at lastSeen.
        assertEquals(Instant.parse("2026-12-20T12:00:00Z"),
            lease.leaseNow(Instant.parse("2026-12-17T12:00:00Z")))
        assertNull(refusal("2026-12-17T12:00:00Z"))
    }

    @Test fun anchoredTimePastExpiryRefusesDespiteRolledBackWallClock() {
        // Withdrawal proof stale but same-boot UTC anchor still valid: the
        // authenticated instant, not the rolled-back wall clock, decides.
        assertEquals(PilotLeaseRefusal.EXPIRED,
            refusal("2027-01-15T09:00:00Z", anchored = "2027-06-01T00:00:00Z"))
        assertEquals(PilotLeaseRefusal.EXPIRED,
            refusal("2026-12-17T12:00:00Z", anchored = "2027-07-01T00:00:00Z"))
        // Anchor still before expiry keeps the lease readable.
        assertNull(refusal("2026-12-17T12:00:00Z", anchored = "2027-05-31T23:59:59Z"))
        assertEquals(Instant.parse("2027-07-01T00:00:00Z"),
            lease.leaseNow(Instant.parse("2026-12-17T12:00:00Z"),
                Instant.parse("2027-07-01T00:00:00Z")))
    }

    @Test fun clockBeforeIssuanceIsIncoherent() {
        assertEquals(PilotLeaseRefusal.CLOCK, refusal("2026-12-01T00:00:00Z"))
    }

    @Test fun knownWithdrawalAndRegistryRevocationWin() {
        assertEquals(PilotLeaseRefusal.WITHDRAWN, refusal("2027-01-01T00:00:00Z", revoked = true))
        assertEquals(PilotLeaseRefusal.WITHDRAWN,
            refusal("2027-01-01T00:00:00Z", known = setOf("r2")))
    }

    @Test fun absentLeaseSubstitutedIdentityOrDifferentKeyRequireReconnect() {
        assertEquals(PilotLeaseRefusal.RECONNECT, refusal("2027-01-01T00:00:00Z", candidate = null))
        assertEquals(PilotLeaseRefusal.RECONNECT, refusal("2027-01-01T00:00:00Z",
            candidate = lease.copy(identity = identity.copy(revisionId = "rX"))))
        assertEquals(PilotLeaseRefusal.RECONNECT,
            refusal("2027-01-01T00:00:00Z", key = "c".repeat(64)))
        assertEquals(PilotLeaseRefusal.RECONNECT, refusal("2027-01-01T00:00:00Z", key = null))
    }

    @Test fun corruptLeaseRequiresReconnect() {
        assertEquals(PilotLeaseRefusal.RECONNECT, refusal("2027-01-01T00:00:00Z",
            candidate = lease.copy(expiresUtc = "2028-01-01T00:00:00Z")))
    }
}
