package apf.mobile.infrastructure.pack.local

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.time.Instant

class LocalPackManagementPolicyTest {
    private val scope = PackChoiceScope("fixture-park", "fr", "essential")
    private val offer = PackChoiceOffer(scope, 100, 200, 320, true)

    @Test fun explicitScopeNetworkAndSpaceAdmission() {
        fun decide(s: PackChoiceScope = scope, o: PackChoiceOffer? = offer,
                   network: PackNetwork = PackNetwork.UNMETERED, metered: Boolean = false,
                   space: Long? = 420, reserve: Long = 100) =
            LocalPackManagementPolicy.choice(s, o, network, metered, space, reserve)
        assertEquals(PackChoiceDecision.READY, decide())
        assertEquals(PackChoiceDecision.NO_VERIFIED_OFFER, decide(o = null))
        assertEquals(PackChoiceDecision.WRONG_SCOPE, decide(s = scope.copy(locale = "en")))
        assertEquals(PackChoiceDecision.UNSUPPORTED_TIER, decide(s = scope.copy(tier = "complete")))
        assertEquals(PackChoiceDecision.NOT_CURRENT, decide(o = offer.copy(currentRightsAndCompatibilityVerified = false)))
        assertEquals(PackChoiceDecision.OFFLINE, decide(network = PackNetwork.OFFLINE))
        assertEquals(PackChoiceDecision.NETWORK_CONFIRMATION, decide(network = PackNetwork.METERED))
        assertEquals(PackChoiceDecision.READY, decide(network = PackNetwork.METERED, metered = true))
        assertEquals(PackChoiceDecision.NETWORK_CONFIRMATION, decide(network = PackNetwork.UNKNOWN, metered = true))
        assertEquals(PackChoiceDecision.SPACE_UNKNOWN, decide(space = null))
        assertEquals(PackChoiceDecision.SPACE_INSUFFICIENT, decide(space = 419))
        assertEquals(PackChoiceDecision.SPACE_INSUFFICIENT, decide(space = Long.MAX_VALUE, reserve = Long.MAX_VALUE))
        assertFailsWith<IllegalArgumentException> { decide(o = offer.copy(transferBytes = Long.MAX_VALUE)) }
        assertFailsWith<IllegalArgumentException> { decide(o = offer.copy(requiredFreeBytes = 299)) }
    }

    @Test fun offlineCopyNeverClaimsCurrentAndExpiryIsExclusive() {
        val now = Instant.parse("2026-12-09T00:00:00Z")
        val end = Instant.parse("2026-12-10T00:00:00Z")
        fun status(expiry: Instant? = end, time: Instant? = now, trusted: Boolean = true,
                   verified: Boolean = true, withdrawn: Boolean = false, revalidated: Boolean = false,
                   network: PackNetwork = PackNetwork.OFFLINE) =
            LocalPackManagementPolicy.freshness(expiry, time, trusted, verified, withdrawn, revalidated, network)
        assertEquals(PackFreshness.OFFLINE_COPY, status(revalidated = true))
        assertEquals(PackFreshness.CURRENT_COPY, status(revalidated = true, network = PackNetwork.UNMETERED))
        assertEquals(PackFreshness.OFFLINE_COPY, status(network = PackNetwork.UNMETERED))
        assertEquals(PackFreshness.OFFLINE_COPY, status(revalidated = true, network = PackNetwork.UNKNOWN))
        assertEquals(PackFreshness.EXPIRED, status(time = end))
        assertEquals(PackFreshness.UNKNOWN_TIME, status(trusted = false))
        assertEquals(PackFreshness.UNKNOWN_TIME, status(time = null))
        assertEquals(PackFreshness.UNAVAILABLE, status(expiry = null))
        assertEquals(PackFreshness.UNAVAILABLE, status(verified = false))
        assertEquals(PackFreshness.WITHDRAWN, status(withdrawn = true, trusted = false))
    }

    @Test fun deletionConfirmationIsExactAndReadersBlockDetach() {
        val empty = LocalPackActivationState("fixture-park", "fr", "essential")
        val first = LocalPackIdentity("fixture-park", "r1", 1, "fr", "essential",
            "a".repeat(64), "2027-01-01T00:00:00Z")
        val active = empty.copy(highWater = 1, active = first)
        val newer = active.copy(highWater = 2, active = first.copy(revisionId = "r2", revisionSequence = 2), previous = first)
        assertEquals(PackRemovalDecision.NOTHING_INSTALLED, LocalPackManagementPolicy.removal(empty, null, false))
        assertEquals(PackRemovalDecision.CONFIRMATION_REQUIRED, LocalPackManagementPolicy.removal(active, null, false))
        assertEquals(PackRemovalDecision.STATE_CHANGED, LocalPackManagementPolicy.removal(newer, active, false))
        assertEquals(PackRemovalDecision.SESSION_ACTIVE, LocalPackManagementPolicy.removal(active, active, true))
        assertEquals(PackRemovalDecision.READY, LocalPackManagementPolicy.removal(active, active, false))
    }
}
