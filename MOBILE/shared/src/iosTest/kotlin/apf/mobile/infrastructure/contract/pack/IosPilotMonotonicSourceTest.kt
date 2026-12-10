package apf.mobile.infrastructure.contract.pack

import kotlin.test.*
import kotlin.time.Instant

class IosPilotMonotonicSourceTest {
    @Test fun nativeSamplesAreNondecreasingWithinOneSource() {
        val source = IosPilotMonotonicSource()
        val first = assertNotNull(source.sample())
        val second = assertNotNull(source.sample())
        assertEquals(first.bootSession, second.bootSession)
        assertTrue(second.elapsedMillis >= first.elapsedMillis)
    }

    @Test fun aRecreatedSourceCannotReuseAnOldAnchor() {
        val source = IosPilotMonotonicSource()
        val initial = assertNotNull(source.sample())
        val utc = Instant.parse("2026-12-10T10:00:00Z")
        val anchor = PilotTrustedTime(utc, utc)
        val same = PilotAnchoredClock(anchor, initial, 60_000L, source::sample)
        assertNotNull(same.now())
        val recreated = IosPilotMonotonicSource()
        assertNotEquals(initial.bootSession, assertNotNull(recreated.sample()).bootSession)
        assertNull(PilotAnchoredClock(anchor, initial, 60_000L, recreated::sample).now())
    }

    @Test fun conversionIsBoundedAndUsesTimespecFraction() {
        assertEquals(2001L, pilotTimespecToMillis(2L, 1_999_999L))
        assertEquals(0L, pilotTimespecToMillis(0L, 999_999L))
        assertNull(pilotTimespecToMillis(-1L, 0L))
        assertNull(pilotTimespecToMillis(1L, -1L))
        assertNull(pilotTimespecToMillis(1L, 1_000_000_000L))
        assertNull(pilotTimespecToMillis(Long.MAX_VALUE, 0L))
        assertNull(pilotTimespecToMillis(Long.MAX_VALUE / 1000L, 999_000_000L))
    }
}
