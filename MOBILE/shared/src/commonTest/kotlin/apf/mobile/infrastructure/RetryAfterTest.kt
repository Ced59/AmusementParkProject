package apf.mobile.infrastructure

import kotlin.time.Instant
import kotlin.test.*

class RetryAfterTest {
    @Test fun dateAndNumericHintsAreBounded() {
        val now = Instant.parse("2026-12-07T20:00:00Z")
        assertEquals(60L, retryAfterSeconds("Mon, 07 Dec 2026 20:01:00 GMT", now))
        assertEquals(0L, retryAfterSeconds("Mon, 07 Dec 2026 19:59:00 GMT", now))
        assertEquals(60L, retryAfterSeconds("60", now))
        assertNull(retryAfterSeconds("Wed, 09 Dec 2026 20:00:00 GMT", now))
        assertNull(retryAfterSeconds("Mon, 99 Dec 2026 20:00:00 GMT", now))
        assertNull(retryAfterSeconds("-1", now))
    }
}
