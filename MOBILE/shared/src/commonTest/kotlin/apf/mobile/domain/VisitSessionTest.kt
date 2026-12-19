package apf.mobile.domain

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.time.Instant

class VisitSessionTest {
    private val t0 = Instant.parse("2026-12-19T09:00:00Z")
    private val t1 = Instant.parse("2026-12-19T10:00:00Z")
    private val t2 = Instant.parse("2026-12-19T11:00:00Z")
    private val t3 = Instant.parse("2026-12-19T12:00:00Z")

    private fun draft() = VisitSession(
        id = "11111111-2222-3333-4444-555555555555",
        target = VisitTarget.park("le-fleury"),
        state = VisitSessionState.DRAFT,
        localDate = "2026-12-19",
        timeZoneId = "Europe/Paris",
        createdAtUtc = t0, updatedAtUtc = t0)

    @Test fun allValidTransitions() {
        val active = draft().transitionTo(VisitSessionState.ACTIVE, t1)
        assertEquals(VisitSessionState.ACTIVE, active?.state)
        assertEquals(t1, active?.startedAtUtc)
        val paused = active!!.transitionTo(VisitSessionState.PAUSED, t2)
        assertEquals(VisitSessionState.PAUSED, paused?.state)
        assertEquals(t1, paused?.startedAtUtc)
        val resumed = paused!!.transitionTo(VisitSessionState.ACTIVE, t3)
        assertEquals(VisitSessionState.ACTIVE, resumed?.state)
        assertEquals(t1, resumed?.startedAtUtc)
        val finished = resumed!!.transitionTo(VisitSessionState.FINISHED,
            Instant.parse("2026-12-19T13:00:00Z"))
        assertEquals(VisitSessionState.FINISHED, finished?.state)
        assertEquals(Instant.parse("2026-12-19T13:00:00Z"), finished?.finishedAtUtc)
        // Direct finish from paused is also valid.
        assertEquals(VisitSessionState.FINISHED,
            paused.transitionTo(VisitSessionState.FINISHED, t3)?.state)
    }

    @Test fun invalidTransitionsAreRefused() {
        assertNull(draft().transitionTo(VisitSessionState.PAUSED, t1))
        assertNull(draft().transitionTo(VisitSessionState.FINISHED, t1))
        assertNull(draft().transitionTo(VisitSessionState.DRAFT, t1))
        val active = draft().transitionTo(VisitSessionState.ACTIVE, t1)!!
        assertNull(active.transitionTo(VisitSessionState.ACTIVE, t2))
        assertNull(active.transitionTo(VisitSessionState.DRAFT, t2))
        val finished = active.transitionTo(VisitSessionState.FINISHED, t2)!!
        assertNull(finished.transitionTo(VisitSessionState.ACTIVE, t3))
        assertNull(finished.transitionTo(VisitSessionState.PAUSED, t3))
        // A transition earlier than the last update is refused (clock guard).
        assertNull(active.transitionTo(VisitSessionState.PAUSED, t0))
    }

    @Test fun validationRejectsBadIdentityTargetAndDates() {
        assertFailsWith<IllegalArgumentException> { draft().copy(id = "not-a-uuid").validate() }
        assertFailsWith<IllegalArgumentException> { VisitTarget("item", "x").validate() }
        assertFailsWith<IllegalArgumentException> { draft().copy(localDate = "19/12/2026").validate() }
        assertFailsWith<IllegalArgumentException> { draft().copy(timeZoneId = "").validate() }
        assertFailsWith<IllegalArgumentException> {
            draft().copy(state = VisitSessionState.FINISHED).validate()
        }
    }

    @Test fun localDateFollowsOffsetAcrossMidnight() {
        // 23:30 UTC is already the next local day at +02:00, still the same at -05:00.
        val instant = Instant.parse("2026-12-19T23:30:00Z")
        assertEquals("2026-12-20", VisitLocalDate.of(instant, 120))
        assertEquals("2026-12-19", VisitLocalDate.of(instant, -300))
        assertEquals("2026-12-19", VisitLocalDate.of(instant, 0))
        // New year and leap day boundaries.
        assertEquals("2027-01-01", VisitLocalDate.of(Instant.parse("2026-12-31T23:00:00Z"), 120))
        assertEquals("2028-02-29", VisitLocalDate.of(Instant.parse("2028-02-29T12:00:00Z"), 0))
        assertEquals("2028-03-01", VisitLocalDate.of(Instant.parse("2028-02-29T23:30:00Z"), 60))
        // Pre-epoch instant stays correct.
        assertEquals("1969-12-31", VisitLocalDate.of(Instant.parse("1969-12-31T12:00:00Z"), 0))
    }
}
