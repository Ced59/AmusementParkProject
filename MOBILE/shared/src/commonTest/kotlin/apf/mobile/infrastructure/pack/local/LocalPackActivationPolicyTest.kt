package apf.mobile.infrastructure.pack.local

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull

class LocalPackActivationPolicyTest {
    private val empty = LocalPackActivationState("fixture-park", "fr", "essential")
    private fun revision(sequence: Long) = LocalPackIdentity("fixture-park", "r$sequence", sequence,
        "fr", "essential", "a".repeat(64), "2027-01-01T00:00:00Z")

    private fun install(state: LocalPackActivationState, sequence: Long) =
        requireNotNull(LocalPackActivationPolicy.activate(state, revision(sequence)) { true })

    @Test fun onlyTwoRevisionsAndMonotoneHighWater() {
        val first = install(empty, 1)
        val second = install(first, 2)
        val third = install(second, 3)
        assertEquals(revision(3), third.active)
        assertEquals(revision(2), third.previous)
        assertEquals(3L, third.highWater)
        assertNull(LocalPackActivationPolicy.activate(third, revision(1)) { true })
        assertNull(LocalPackActivationPolicy.activate(third, revision(3)) { true })
    }

    @Test fun candidateFailureNeverChangesActive() {
        val current = install(empty, 1)
        assertNull(LocalPackActivationPolicy.activate(current, revision(2)) { false })
        assertEquals(revision(1), current.active)
        assertEquals(1L, current.highWater)
        assertNull(LocalPackActivationPolicy.activate(current, revision(2).copy(locale = "en")) { true })
        assertNull(LocalPackActivationPolicy.activate(current, revision(2).copy(revisionId = "r1")) { true })
    }

    @Test fun recoveryPreservesHighWaterAndOnlyUsesEligibleRetainedRevision() {
        val current = install(install(empty, 1), 2)
        val restored = LocalPackActivationPolicy.recover(current) { it.revisionSequence == 1L }
        assertEquals(revision(1), restored.active)
        assertNull(restored.previous)
        assertEquals(2L, restored.highWater)
        assertNull(LocalPackActivationPolicy.activate(restored, revision(2)) { true })
        assertEquals(revision(3), install(restored, 3).active)
        val missing = LocalPackActivationPolicy.recover(current) { false }
        assertNull(missing.active)
        assertNull(missing.previous)
        assertEquals(2L, missing.highWater)
        assertEquals(current, LocalPackActivationPolicy.recover(current) { true })
    }

    @Test fun exactReinstallAfterRemovalOnly() {
        val installed = install(install(empty, 1), 2)
        val detached = installed.copy(active = null, previous = null)
        val reinstalled = requireNotNull(
            LocalPackActivationPolicy.activate(detached, revision(2), revision(2)) { true })
        assertEquals(revision(2), reinstalled.active)
        assertNull(reinstalled.previous)
        assertEquals(2L, reinstalled.highWater)
        // Lower, substituted identity, still-active and ineligible all refuse.
        assertNull(LocalPackActivationPolicy.activate(detached, revision(1), revision(2)) { true })
        assertNull(LocalPackActivationPolicy.activate(detached,
            revision(2).copy(revisionId = "substituted"), revision(2)) { true })
        assertNull(LocalPackActivationPolicy.activate(detached,
            revision(2).copy(payloadSha256 = "b".repeat(64)), revision(2)) { true })
        assertNull(LocalPackActivationPolicy.activate(installed, revision(2), revision(2)) { true })
        assertNull(LocalPackActivationPolicy.activate(detached, revision(2), revision(2)) { false })
        assertNull(LocalPackActivationPolicy.activate(detached, revision(2)) { true })
    }

    @Test fun neverRetainsAnIneligiblePreviousOrAcceptsMalformedState() {
        val current = install(empty, 1)
        val updated = requireNotNull(LocalPackActivationPolicy.activate(current, revision(2)) {
            it.revisionSequence == 2L
        })
        assertNull(updated.previous)
        assertFailsWith<IllegalArgumentException> {
            LocalPackActivationPolicy.recover(current.copy(highWater = 0)) { true }
        }
        assertFailsWith<IllegalArgumentException> {
            LocalPackActivationPolicy.recover(current.copy(active = null, previous = revision(1))) { true }
        }
    }
}
