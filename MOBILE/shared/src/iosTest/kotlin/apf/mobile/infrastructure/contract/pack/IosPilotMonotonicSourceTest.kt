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

    @Test fun conversionIsBoundedAndUsesTimebaseFraction() {
        assertEquals(2L, pilotMachTicksToMillis(1_000_000uL, 2u, 1u))
        assertEquals(1L, pilotMachTicksToMillis(3_000_001uL, 1u, 3u))
        assertEquals(0L, pilotMachTicksToMillis(999_999uL, 1u, 1u))
        assertNull(pilotMachTicksToMillis(1uL, 0u, 1u))
        assertNull(pilotMachTicksToMillis(1uL, 1u, 0u))
        assertNull(pilotMachTicksToMillis(ULong.MAX_VALUE, 2u, 1u))
    }
}
