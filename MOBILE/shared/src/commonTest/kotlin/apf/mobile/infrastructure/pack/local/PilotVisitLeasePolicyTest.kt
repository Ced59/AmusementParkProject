package apf.mobile.infrastructure.pack.local

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.test.assertFailsWith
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

    @Test fun canonicalLeaseUtcIsFixedWidthAndLexicographicOrderIsChronological() {
        assertEquals("2026-12-16T12:00:00.000000000Z",
            Instant.parse("2026-12-16T12:00:00Z").toLeaseUtc())
        assertEquals("2026-12-16T12:00:00.500000000Z",
            Instant.parse("2026-12-16T12:00:00.500Z").toLeaseUtc())
        assertEquals("2026-12-16T12:00:00.123456789Z",
            Instant.parse("2026-12-16T12:00:00.123456789Z").toLeaseUtc())
        // Legacy spellings canonicalize to the same fixed-width form.
        assertEquals("2026-12-16T12:00:00.000000000Z", canonicalLeaseUtc("2026-12-16T12:00:00Z"))
        assertEquals("2026-12-16T12:00:00.500000000Z", canonicalLeaseUtc("2026-12-16T12:00:00.5Z"))
        // Same second: whole < fractional, and canonical text order agrees.
        val whole = canonicalLeaseUtc("2026-12-16T12:00:00Z")
        val fractional = canonicalLeaseUtc("2026-12-16T12:00:00.000000001Z")
        assertTrue(whole < fractional)
        assertEquals(Instant.parse("2026-12-16T12:00:00.123456789Z"),
            leaseInstant("2026-12-16T12:00:00.123456789Z"))
        assertEquals(Instant.parse("2028-02-29T23:59:59.999999999Z"),
            leaseInstant(Instant.parse("2028-02-29T23:59:59.999999999Z").toLeaseUtc()))
    }

    @Test fun leaseInstantParsingIsStrict() {
        for (bad in listOf("2026-12-16T12:00:00", "2026-12-16T12:00:00+00:00",
            "2026-12-16T12:00:00.1234567890Z", "2026-12-16t12:00:00z",
            "0000-12-16T12:00:00Z", "2026-13-16T12:00:00Z", "2026-02-30T12:00:00Z",
            "2027-02-29T12:00:00Z", "2026-12-16T24:00:00Z", "2026-12-16T12:00:60Z",
            "2026-12-16 12:00:00Z", "not-a-date", "")) {
            assertFailsWith<IllegalArgumentException>(bad) { leaseInstant(bad) }
        }
    }

    @Test fun fractionalIssuedAndLastSeenAreAcceptedExpiresStaysWholeSecond() {
        val fractional = lease.copy(issuedUtc = "2026-12-16T12:00:00.500Z",
            lastSeenUtc = "2027-05-31T23:59:59.999999999Z")
        fractional.validate()
        assertNull(refusal("2026-12-16T12:00:00.500Z", candidate = fractional))
        assertEquals(PilotLeaseRefusal.CLOCK,
            refusal("2026-12-16T12:00:00.499999999Z", candidate = fractional))
        // Expiry is the manifest whole-second instant, matched exactly: a
        // fractional spelling is corrupt even for the same instant.
        val fractionalExpiry = lease.copy(
            identity = identity.copy(expiresUtc = "2027-06-01T00:00:00.000000000Z"),
            expiresUtc = "2027-06-01T00:00:00.000000000Z")
        assertFailsWith<IllegalArgumentException> { fractionalExpiry.validate() }
        assertEquals(PilotLeaseRefusal.RECONNECT,
            refusal("2027-01-01T00:00:00Z", candidate = fractionalExpiry,
                active = fractionalExpiry.identity))
    }

    @Test fun fractionalLastSeenAtExpirySecondStaysExpiredAfterRollback() {
        val expired = lease.copy(lastSeenUtc = "2027-06-01T00:00:00.500000000Z")
        assertEquals(PilotLeaseRefusal.EXPIRED,
            refusal("2026-12-17T12:00:00Z", candidate = expired))
        val justBefore = lease.copy(lastSeenUtc = "2027-05-31T23:59:59.999999999Z")
        assertNull(refusal("2026-12-17T12:00:00Z", candidate = justBefore))
        assertEquals(PilotLeaseRefusal.EXPIRED, refusal("2026-12-17T12:00:00Z",
            anchored = "2027-06-01T00:00:00.000000001Z"))
    }
}
