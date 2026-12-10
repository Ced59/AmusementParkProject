package apf.mobile.infrastructure.contract.pack

import kotlin.test.*
import kotlin.time.Instant
import kotlin.time.Duration.Companion.milliseconds

class PilotAnchoredClockTest {
    private val instant = Instant.parse("2026-12-10T10:00:00Z")
    private val anchor = PilotTrustedTime(instant, instant + 100.milliseconds)
    private val start = PilotMonotonicSample("boot-a", 1234)

    @Test fun sameBootContinuityExpandsUncertaintyWithoutWallClock() {
        val later = PilotMonotonicSample("boot-a", 11_234)
        val clock = PilotAnchoredClock(anchor, start, 20_000) { later }
        val bounds = assertNotNull(clock.now())
        assertEquals(instant + 9_998.milliseconds, bounds.earliest)
        assertEquals(instant + 10_102.milliseconds, bounds.latest)
        // Recreated instance can use the same independently protected anchor
        // on the same OS boot; this is not a test of anchor persistence.
        assertEquals(bounds, PilotAnchoredClock(anchor, start, 20_000) { later }.now())
    }

    @Test fun rebootBackwardCounterMissingSourceAndExpiryFailClosed() {
        for (sample in listOf(null, PilotMonotonicSample("boot-b", 2_000),
            PilotMonotonicSample("boot-a", 1233), PilotMonotonicSample("boot-a", 21_234))) {
            assertNull(PilotAnchoredClock(anchor, start, 20_000) { sample }.now())
        }
        assertFails { PilotAnchoredClock(anchor, start, 86_400_001) { start } }
        assertFails { PilotAnchoredClock(PilotTrustedTime(instant, instant + 5001.milliseconds),
            start, 20_000) { start } }
    }
}
