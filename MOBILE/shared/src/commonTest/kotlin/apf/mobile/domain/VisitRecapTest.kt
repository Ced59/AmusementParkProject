package apf.mobile.domain

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant

class VisitRecapTest {
    private val start = Instant.parse("2026-12-19T09:00:00Z")
    private val end = Instant.parse("2026-12-19T17:30:00Z")

    private fun finishedSession() = VisitSession(
        id = "11111111-2222-3333-4444-555555555555",
        target = VisitTarget.park("le-fleury"),
        state = VisitSessionState.FINISHED,
        localDate = "2026-12-19",
        timeZoneId = "Europe/Paris",
        createdAtUtc = start, updatedAtUtc = end,
        startedAtUtc = start, finishedAtUtc = end)

    private var sequence = 0
    private fun entry(item: String, kind: VisitEntryKind, at: String) = VisitJournalEntry(
        id = "11111111-2222-3333-4444-" + (++sequence).toString().padStart(12, '0'),
        sessionId = "11111111-2222-3333-4444-555555555555",
        itemId = item, itemName = item, kind = kind,
        occurredAtUtc = Instant.parse(at),
        gestureId = "22222222-3333-4444-5555-" + sequence.toString().padStart(12, '0'))

    @Test fun recapCountsEachKindSeparatelyAndNeverTurnsAMealIntoARide() {
        val entries = listOf(
            entry("la-warotte", VisitEntryKind.RIDE, "2026-12-19T10:00:00Z"),
            entry("la-warotte", VisitEntryKind.RIDE, "2026-12-19T11:00:00Z"),
            entry("le-bar", VisitEntryKind.MEAL, "2026-12-19T12:00:00Z"),
            entry("show-1", VisitEntryKind.SHOW, "2026-12-19T14:00:00Z"),
            entry("shop-1", VisitEntryKind.SHOP, "2026-12-19T15:00:00Z"),
            entry("aid-1", VisitEntryKind.SERVICE, "2026-12-19T16:00:00Z"))
        val recap = VisitRecap.of(finishedSession(), entries)
        assertEquals(6, recap.totalEntries)
        assertEquals(2, recap.rideCount)
        assertEquals(2, recap.countsByKind[VisitEntryKind.RIDE])
        assertEquals(1, recap.countsByKind[VisitEntryKind.MEAL])
        assertEquals(1, recap.countsByKind[VisitEntryKind.SHOW])
        assertEquals(1, recap.countsByKind[VisitEntryKind.SHOP])
        assertEquals(1, recap.countsByKind[VisitEntryKind.SERVICE])
        // Distinct items: la-warotte counts once despite its two rides.
        assertEquals(5, recap.distinctItems)
        // The timeline is the stored journal, untouched.
        assertEquals(entries, recap.entries)
    }

    @Test fun durationIsTheRealStartToFinishSpan() {
        val recap = VisitRecap.of(finishedSession(), emptyList())
        assertEquals(8.hours + 30.minutes, recap.duration)
    }

    @Test fun durationIsAbsentRatherThanInventedWhenAStampIsMissing() {
        // A session that is not finished has no duration, even with a
        // start stamp: the recap never estimates one (MOB-VIS-07).
        val open = finishedSession().copy(
            state = VisitSessionState.ACTIVE, finishedAtUtc = null, updatedAtUtc = start)
        assertNull(VisitRecap.of(open, emptyList()).duration)
        // A finished session without a start stamp has no duration
        // either — nothing is derived from the creation stamp instead.
        val noStart = finishedSession().copy(startedAtUtc = null)
        assertNull(VisitRecap.of(noStart, emptyList()).duration)
    }

    @Test fun emptyJournalRecapIsExact() {
        val recap = VisitRecap.of(finishedSession(), emptyList())
        assertEquals(0, recap.totalEntries)
        assertEquals(0, recap.rideCount)
        assertEquals(0, recap.distinctItems)
        assertEquals(emptyMap(), recap.countsByKind)
    }
}
