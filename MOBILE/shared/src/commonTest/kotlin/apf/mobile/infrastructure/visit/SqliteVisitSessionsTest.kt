package apf.mobile.infrastructure.visit

import apf.mobile.application.CatalogResult
import apf.mobile.application.VisitClock
import apf.mobile.application.VisitCorrectionResult
import apf.mobile.domain.VisitEntryKind
import apf.mobile.domain.VisitLocalDate
import apf.mobile.domain.VisitSessionState
import apf.mobile.domain.VisitTarget
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Runnable
import kotlinx.coroutines.test.runTest
import kotlin.coroutines.CoroutineContext
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant

class SqliteVisitSessionsTest {
    private class FakeClock(
        var instant: Instant = Instant.parse("2026-12-19T09:00:00Z"),
        var zone: String = "Europe/Paris",
        var offsetMinutes: Int = 60,
    ) : VisitClock {
        override fun now(): Instant = instant
        override fun timeZoneId(): String = zone
        override fun utcOffsetMinutesAt(instant: Instant): Int = offsetMinutes
    }

    /** One daylight-saving transition: [beforeMinutes] before
     * [transition], [afterMinutes] from then on. Europe/Paris spring
     * forward 2026 is (2026-03-29T01:00:00Z, +01:00, +02:00) — 02:00
     * local becomes 03:00 local; fall back 2026 is
     * (2026-10-25T01:00:00Z, +02:00, +01:00) — 03:00 local becomes
     * 02:00 local again. */
    private class DstClock(
        var instant: Instant,
        private val transition: Instant,
        private val beforeMinutes: Int,
        private val afterMinutes: Int,
    ) : VisitClock {
        override fun now(): Instant = instant
        override fun timeZoneId(): String = "Europe/Paris"
        override fun utcOffsetMinutesAt(instant: Instant): Int =
            if (instant < transition) beforeMinutes else afterMinutes
    }

    private var sequence = 0
    private fun newId(): String = "11111111-2222-3333-4444-" + (++sequence).toString().padStart(12, '0')

    private fun port(db: FakeVisitSqliteConnection, clock: VisitClock, park: String = "le-fleury") =
        SqliteVisitSessions(SqliteVisitSessionStore(db), clock, ::newId, park)

    /** Records every dispatch, then runs the block inline: if the port did
     * its synchronous SQLite work on the caller's context instead of
     * hopping to the injected storage dispatcher, [dispatches] stays 0. */
    private class RecordingDispatcher : CoroutineDispatcher() {
        var dispatches = 0
        override fun dispatch(context: CoroutineContext, block: Runnable) {
            dispatches++
            block.run()
        }
    }

    @Test fun storageWorkRunsOnTheInjectedDispatcher() = runTest {
        val dispatcher = RecordingDispatcher()
        val sessions = SqliteVisitSessions(
            SqliteVisitSessionStore(FakeVisitSqliteConnection()), FakeClock(), ::newId,
            "le-fleury", storageDispatcher = dispatcher)
        // Even a plain read must hop: no SQLite call on the caller's thread.
        assertNull((sessions.current() as CatalogResult.Data).value)
        assertTrue(dispatcher.dispatches > 0)
        val beforeStart = dispatcher.dispatches
        val started = (sessions.start(VisitTarget.park("le-fleury")) as CatalogResult.Data).value
        assertEquals(VisitSessionState.ACTIVE, started.state)
        assertTrue(dispatcher.dispatches > beforeStart)
        val beforePause = dispatcher.dispatches
        assertEquals(VisitSessionState.PAUSED,
            (sessions.pause(started.id) as CatalogResult.Data).value.state)
        assertTrue(dispatcher.dispatches > beforePause)
    }

    @Test fun migrationFromEmptyV0CreatesV3Schema() = runTest {
        val db = FakeVisitSqliteConnection()
        assertEquals(0, db.userVersion)
        val sessions = port(db, FakeClock())
        assertEquals(3, db.userVersion)
        assertEquals(SqliteVisitSessionStore.APPLICATION_ID, db.applicationId)
        assertNull((sessions.current() as CatalogResult.Data).value)
        // Reopening an already migrated database is a no-op.
        port(db, FakeClock())
        assertEquals(3, db.userVersion)
    }

    @Test fun migrationV1ToV3PreservesTheSession() = runTest {
        // A database exactly as IMP-027 left it: user_version 1, the
        // application ID set, one open session row and no ride table.
        val db = FakeVisitSqliteConnection()
        db.userVersion = 1
        db.applicationId = SqliteVisitSessionStore.APPLICATION_ID
        db.rows += mutableListOf(
            "11111111-2222-3333-4444-000000000001", "park", "le-fleury", "active",
            "2026-12-19", "Europe/Paris", "2026-12-19T09:00:00Z", "2026-12-19T09:00:00Z",
            "2026-12-19T09:00:00Z", null)
        val sessions = port(db, FakeClock())
        assertEquals(3, db.userVersion)
        val recovered = (sessions.current() as CatalogResult.Data).value
        assertEquals("11111111-2222-3333-4444-000000000001", recovered?.id)
        assertEquals(VisitSessionState.ACTIVE, recovered?.state)
        // The migrated session starts with an empty journal.
        assertEquals(emptyList(), (sessions.entries(recovered!!.id) as CatalogResult.Data).value)
    }

    @Test fun migrationV2ToV3PreservesRidesAsRideEntries() = runTest {
        // A database exactly as IMP-029 left it: user_version 2, one open
        // session and two ride occurrences in `visit_ride`.
        val db = FakeVisitSqliteConnection()
        db.userVersion = 2
        db.applicationId = SqliteVisitSessionStore.APPLICATION_ID
        db.rows += mutableListOf(
            "11111111-2222-3333-4444-000000000001", "park", "le-fleury", "active",
            "2026-12-19", "Europe/Paris", "2026-12-19T09:00:00Z", "2026-12-19T09:00:00Z",
            "2026-12-19T09:00:00Z", null)
        db.rideRows += mutableListOf(
            "11111111-2222-3333-4444-000000000101", "11111111-2222-3333-4444-000000000001",
            "la-warotte", "La Warotte", "2026-12-19T10:00:00Z",
            "11111111-2222-3333-4444-000000000201")
        db.rideRows += mutableListOf(
            "11111111-2222-3333-4444-000000000102", "11111111-2222-3333-4444-000000000001",
            "la-warotte", "La Warotte", "2026-12-19T11:00:00Z",
            "11111111-2222-3333-4444-000000000202")
        val sessions = port(db, FakeClock())
        assertEquals(3, db.userVersion)
        // The journal holds both occurrences, as entries of kind RIDE,
        // with IDs, instants and gesture IDs conserved.
        val entries = (sessions.entries("11111111-2222-3333-4444-000000000001")
            as CatalogResult.Data).value
        assertEquals(2, entries.size)
        assertTrue(entries.all { it.kind == VisitEntryKind.RIDE })
        assertEquals("11111111-2222-3333-4444-000000000101", entries[0].id)
        assertEquals(Instant.parse("2026-12-19T11:00:00Z"), entries[1].occurredAtUtc)
        assertEquals("11111111-2222-3333-4444-000000000202", entries[1].gestureId)
        // The v2 ride rows themselves are untouched by the migration.
        assertEquals(2, db.rideRows.size)
    }

    private var gestureSequence = 0
    private fun newGesture(): String =
        "22222222-3333-4444-5555-" + (++gestureSequence).toString().padStart(12, '0')

    @Test fun entriesAreCommittedBeforeReturnAndSurviveKill() = runTest {
        val db = FakeVisitSqliteConnection()
        val clock = FakeClock()
        val sessions = port(db, clock)
        val started = (sessions.start(VisitTarget.park("le-fleury")) as CatalogResult.Data).value
        val gesture = newGesture()
        val entry = (sessions.recordEntry(started.id, "la-warotte", "La Warotte",
            VisitEntryKind.RIDE, gesture) as CatalogResult.Data).value
        assertEquals(started.id, entry.sessionId)
        assertEquals("la-warotte", entry.itemId)
        assertEquals(VisitEntryKind.RIDE, entry.kind)
        assertEquals(clock.instant, entry.occurredAtUtc)
        // Kill: a brand new port over the same database content reads the
        // committed entry back, with its name snapshot intact.
        val recovered = (port(db, clock).entries(started.id) as CatalogResult.Data).value
        assertEquals(listOf(entry), recovered)
        assertEquals("La Warotte", recovered.single().itemName)
    }

    @Test fun everyKindIsRecordableAndKeepsItsType() = runTest {
        val db = FakeVisitSqliteConnection()
        val clock = FakeClock()
        val sessions = port(db, clock)
        val started = (sessions.start(VisitTarget.park("le-fleury")) as CatalogResult.Data).value
        val recorded = listOf(
            Triple("la-warotte", "La Warotte", VisitEntryKind.RIDE),
            Triple("le-spectacle", "Le Spectacle", VisitEntryKind.SHOW),
            Triple("le-restaurant", "Le Restaurant", VisitEntryKind.MEAL),
            Triple("la-boutique", "La Boutique", VisitEntryKind.SHOP),
            Triple("les-toilettes", "Les Toilettes", VisitEntryKind.SERVICE),
        ).map { (itemId, itemName, kind) ->
            clock.instant += 60.seconds
            (sessions.recordEntry(started.id, itemId, itemName, kind, newGesture())
                as CatalogResult.Data).value
        }
        val entries = (sessions.entries(started.id) as CatalogResult.Data).value
        assertEquals(recorded, entries)
        // The typology is explicit and conserved: exactly one ride, and
        // the service entry is stored as a service — it can never be read
        // back as a ride (MOB-VIS-04).
        assertEquals(1, entries.count { it.kind == VisitEntryKind.RIDE })
        assertEquals(VisitEntryKind.SERVICE, entries.last().kind)
        assertEquals(5, SqliteVisitSessionStore(db).entryCount(started.id))
    }

    @Test fun sameGestureReplayedCountsOnceDistinctGesturesCountTwice() = runTest {
        val db = FakeVisitSqliteConnection()
        val sessions = port(db, FakeClock())
        val started = (sessions.start(VisitTarget.park("le-fleury")) as CatalogResult.Data).value
        val gesture = newGesture()
        val first = (sessions.recordEntry(started.id, "la-warotte", "La Warotte",
            VisitEntryKind.RIDE, gesture) as CatalogResult.Data).value
        // Replay of the SAME gesture (recomposition / double dispatch):
        // the stored entry comes back, no second ride is counted.
        val replay = (sessions.recordEntry(started.id, "la-warotte", "La Warotte",
            VisitEntryKind.RIDE, gesture) as CatalogResult.Data).value
        assertEquals(first.id, replay.id)
        assertEquals(1, SqliteVisitSessionStore(db).entryCount(started.id))
        // A new gesture is a new intentional tap: a second ride counts.
        val second = (sessions.recordEntry(started.id, "la-warotte", "La Warotte",
            VisitEntryKind.RIDE, newGesture()) as CatalogResult.Data).value
        assertNotEquals(first.id, second.id)
        assertEquals(2, SqliteVisitSessionStore(db).entryCount(started.id))
        assertEquals(listOf(first, second),
            (sessions.entries(started.id) as CatalogResult.Data).value)
    }

    @Test fun removeEntryRemovesExactlyTheTargetedEntry() = runTest {
        val db = FakeVisitSqliteConnection()
        val sessions = port(db, FakeClock())
        val started = (sessions.start(VisitTarget.park("le-fleury")) as CatalogResult.Data).value
        val first = (sessions.recordEntry(started.id, "la-warotte", "La Warotte",
            VisitEntryKind.RIDE, newGesture()) as CatalogResult.Data).value
        val second = (sessions.recordEntry(started.id, "la-warotte", "La Warotte",
            VisitEntryKind.RIDE, newGesture()) as CatalogResult.Data).value
        val removed = (sessions.removeEntry(first.id) as CatalogResult.Data).value
        assertEquals(first, removed)
        // The other entry of the same item is untouched.
        assertEquals(listOf(second), (sessions.entries(started.id) as CatalogResult.Data).value)
        // Removing an unknown (or already removed) ID is refused.
        assertEquals(CatalogResult.InvalidResponse, sessions.removeEntry(first.id))
        assertEquals(CatalogResult.InvalidResponse,
            sessions.removeEntry("11111111-2222-3333-4444-999999999999"))
        assertEquals(1, SqliteVisitSessionStore(db).entryCount(started.id))
    }

    @Test fun correctEntryTimeUsesLocalWallTimeAndReordersTheJournal() = runTest {
        val db = FakeVisitSqliteConnection()
        // FakeClock: Europe/Paris at +01:00.
        val clock = FakeClock(Instant.parse("2026-12-19T09:00:00Z"))
        val sessions = port(db, clock)
        val started = (sessions.start(VisitTarget.park("le-fleury")) as CatalogResult.Data).value
        // 09:00 UTC = 10:00 local.
        val first = (sessions.recordEntry(started.id, "la-warotte", "La Warotte",
            VisitEntryKind.RIDE, newGesture()) as CatalogResult.Data).value
        clock.instant = Instant.parse("2026-12-19T10:00:00Z")
        val meal = (sessions.recordEntry(started.id, "le-restaurant", "Le Restaurant",
            VisitEntryKind.MEAL, newGesture()) as CatalogResult.Data).value
        // The meal actually happened at 09:30 local = 08:30 UTC: after
        // correction the stored journal is re-read in the corrected order
        // (MOB-VIS-05: timeline and counters agree after correction).
        val corrected = (sessions.correctEntryTime(meal.id, 9, 30) as VisitCorrectionResult.Corrected).entry
        assertEquals(Instant.parse("2026-12-19T08:30:00Z"), corrected.occurredAtUtc)
        assertEquals(meal.id, corrected.id)
        assertEquals(VisitEntryKind.MEAL, corrected.kind)
        val reread = (port(db, clock).entries(started.id) as CatalogResult.Data).value
        assertEquals(listOf(corrected, first), reread)
        // An invalid time and an unknown entry are plain refusals,
        // nothing moves.
        assertEquals(VisitCorrectionResult.Refused, sessions.correctEntryTime(first.id, 24, 0))
        assertEquals(VisitCorrectionResult.Refused, sessions.correctEntryTime(first.id, 10, 60))
        assertEquals(VisitCorrectionResult.Refused,
            sessions.correctEntryTime("11111111-2222-3333-4444-999999999999", 10, 0))
        assertEquals(listOf(corrected, first),
            (sessions.entries(started.id) as CatalogResult.Data).value)
        // The journal of a finished session is closed to correction.
        sessions.finish(started.id)
        assertEquals(VisitCorrectionResult.Refused, sessions.correctEntryTime(first.id, 11, 0))
    }

    @Test fun correctionOnAWholeSecondStaysBeforeAFractionalRecording() = runTest {
        val db = FakeVisitSqliteConnection()
        // FakeClock: Europe/Paris at +01:00.
        val clock = FakeClock(Instant.parse("2026-12-19T09:00:00.500Z"))
        val sessions = port(db, clock)
        val started = (sessions.start(VisitTarget.park("le-fleury")) as CatalogResult.Data).value
        // Recorded with a fractional second: 09:00:00.500 UTC.
        val fractional = (sessions.recordEntry(started.id, "la-warotte", "La Warotte",
            VisitEntryKind.RIDE, newGesture()) as CatalogResult.Data).value
        assertEquals(Instant.parse("2026-12-19T09:00:00.500Z"), fractional.occurredAtUtc)
        clock.instant = Instant.parse("2026-12-19T09:05:00Z")
        val meal = (sessions.recordEntry(started.id, "le-restaurant", "Le Restaurant",
            VisitEntryKind.MEAL, newGesture()) as CatalogResult.Data).value
        // The meal is corrected to exactly 10:00 local = 09:00:00 UTC, a
        // whole second: chronologically it precedes the fractional
        // recording by half a second. The stored TEXT would sort it
        // AFTER ('.' < 'Z' puts "...00.500Z" before "...00Z") — the
        // inversion behind the Codex finding: the journal order, and
        // therefore the entry an undo-last targets, must follow the
        // parsed instants, never the text.
        val corrected = (sessions.correctEntryTime(meal.id, 10, 0) as VisitCorrectionResult.Corrected).entry
        assertEquals(Instant.parse("2026-12-19T09:00:00Z"), corrected.occurredAtUtc)
        val reread = (port(db, clock).entries(started.id) as CatalogResult.Data).value
        assertEquals(listOf(corrected, fractional), reread)
        assertEquals(fractional, reread.last())
        // Both writes use the fixed-width canonical form, so the stored
        // text itself is chronological too.
        assertEquals("2026-12-19T09:00:00.500000000Z",
            db.journalRows.single { it[0] == fractional.id }[5])
        assertEquals("2026-12-19T09:00:00.000000000Z",
            db.journalRows.single { it[0] == corrected.id }[5])
    }

    @Test fun entriesStayChronologicalForLegacyMixedWidthStoredInstants() = runTest {
        // A journal written before the canonical stored form existed:
        // one fractional text and one whole-second text side by side.
        // Read back, the order must follow the parsed instants, not the
        // text ('...00.500Z' sorts before '...00Z' as text).
        val db = FakeVisitSqliteConnection()
        db.userVersion = 3
        db.applicationId = SqliteVisitSessionStore.APPLICATION_ID
        db.rows += mutableListOf(
            "11111111-2222-3333-4444-000000000001", "park", "le-fleury", "active",
            "2026-12-19", "Europe/Paris", "2026-12-19T08:00:00Z", "2026-12-19T08:00:00Z",
            "2026-12-19T08:00:00Z", null)
        db.journalRows += mutableListOf(
            "11111111-2222-3333-4444-000000000101", "11111111-2222-3333-4444-000000000001",
            "la-warotte", "La Warotte", "ride", "2026-12-19T09:00:00.500Z",
            "11111111-2222-3333-4444-000000000201")
        db.journalRows += mutableListOf(
            "11111111-2222-3333-4444-000000000102", "11111111-2222-3333-4444-000000000001",
            "le-restaurant", "Le Restaurant", "meal", "2026-12-19T09:00:00Z",
            "11111111-2222-3333-4444-000000000202")
        val sessions = port(db, FakeClock())
        val entries = (sessions.entries("11111111-2222-3333-4444-000000000001")
            as CatalogResult.Data).value
        assertEquals(listOf("11111111-2222-3333-4444-000000000102",
            "11111111-2222-3333-4444-000000000101"), entries.map { it.id })
        assertEquals(Instant.parse("2026-12-19T09:00:00.500Z"), entries.last().occurredAtUtc)
    }

    @Test fun correctEntryTimeRefusesAFutureInstantAndAcceptsNowAndPast() = runTest {
        val db = FakeVisitSqliteConnection()
        // FakeClock: Europe/Paris at +01:00; now = 10:00 UTC = 11:00 local.
        val clock = FakeClock(Instant.parse("2026-12-19T10:00:00Z"))
        val sessions = port(db, clock)
        val started = (sessions.start(VisitTarget.park("le-fleury")) as CatalogResult.Data).value
        val entry = (sessions.recordEntry(started.id, "la-warotte", "La Warotte",
            VisitEntryKind.RIDE, newGesture()) as CatalogResult.Data).value
        assertEquals(Instant.parse("2026-12-19T10:00:00Z"), entry.occurredAtUtc)
        // 11:01 local = 10:01 UTC is later than now: refused AS FUTURE —
        // its own outcome, distinct from every other refusal — and the
        // stored journal is exactly as before (no write).
        assertEquals(VisitCorrectionResult.InFuture, sessions.correctEntryTime(entry.id, 11, 1))
        assertEquals(VisitCorrectionResult.InFuture, sessions.correctEntryTime(entry.id, 23, 59))
        assertEquals(listOf(entry), (sessions.entries(started.id) as CatalogResult.Data).value)
        // Exactly now (11:00 local = 10:00 UTC) is accepted.
        val atNow = (sessions.correctEntryTime(entry.id, 11, 0) as VisitCorrectionResult.Corrected).entry
        assertEquals(Instant.parse("2026-12-19T10:00:00Z"), atNow.occurredAtUtc)
        // A past time (09:30 local = 08:30 UTC) is accepted.
        val past = (sessions.correctEntryTime(entry.id, 9, 30) as VisitCorrectionResult.Corrected).entry
        assertEquals(Instant.parse("2026-12-19T08:30:00Z"), past.occurredAtUtc)
        assertEquals(listOf(past), (sessions.entries(started.id) as CatalogResult.Data).value)
    }

    @Test fun correctEntryTimeResolvesTheOffsetAtTheTargetInstantAcrossDst() = runTest {
        val db = FakeVisitSqliteConnection()
        // Spring-forward morning in Europe/Paris: the entry is recorded
        // at 00:30 local (+01:00) on 2026-03-29, before the 01:00 UTC
        // change; "now" is later that morning, at +02:00.
        val clock = DstClock(Instant.parse("2026-03-28T23:30:00Z"),
            Instant.parse("2026-03-29T01:00:00Z"), 60, 120)
        val sessions = port(db, clock)
        val started = (sessions.start(VisitTarget.park("le-fleury")) as CatalogResult.Data).value
        val entry = (sessions.recordEntry(started.id, "la-warotte", "La Warotte",
            VisitEntryKind.RIDE, newGesture()) as CatalogResult.Data).value
        assertEquals(Instant.parse("2026-03-28T23:30:00Z"), entry.occurredAtUtc)
        clock.instant = Instant.parse("2026-03-29T06:00:00Z")
        // The ride actually happened at 03:30 local, AFTER the change:
        // the offset in force at the target is +02:00, so 03:30 local is
        // 01:30 UTC. Reusing the origin offset (+01:00) would have stored
        // 02:30 UTC, whose wall time reads 04:30 — not what was entered
        // (IMP-030 review, DST finding).
        val corrected = (sessions.correctEntryTime(entry.id, 3, 30)
            as VisitCorrectionResult.Corrected).entry
        assertEquals(Instant.parse("2026-03-29T01:30:00Z"), corrected.occurredAtUtc)
        assertEquals("03:30", VisitLocalDate.timeOfDay(corrected.occurredAtUtc,
            clock.utcOffsetMinutesAt(corrected.occurredAtUtc)))
        assertEquals(listOf(corrected), (sessions.entries(started.id) as CatalogResult.Data).value)
    }

    @Test fun correctEntryTimeRefusesANonexistentWallTimeInTheSpringForwardGap() = runTest {
        val db = FakeVisitSqliteConnection()
        val clock = DstClock(Instant.parse("2026-03-28T23:30:00Z"),
            Instant.parse("2026-03-29T01:00:00Z"), 60, 120)
        val sessions = port(db, clock)
        val started = (sessions.start(VisitTarget.park("le-fleury")) as CatalogResult.Data).value
        val entry = (sessions.recordEntry(started.id, "la-warotte", "La Warotte",
            VisitEntryKind.RIDE, newGesture()) as CatalogResult.Data).value
        clock.instant = Instant.parse("2026-03-29T06:00:00Z")
        // 02:30 local does not exist on 2026-03-29 in Europe/Paris (the
        // clock jumps 02:00 → 03:00): the offset iteration oscillates
        // and no instant displays as 02:30 that day. The correction is
        // refused and the stored journal is exactly as before — never a
        // silent commit of an instant displaying 03:30 (IMP-030 review,
        // non-convergence finding).
        assertEquals(VisitCorrectionResult.Refused, sessions.correctEntryTime(entry.id, 2, 30))
        assertEquals(listOf(entry), (sessions.entries(started.id) as CatalogResult.Data).value)
    }

    @Test fun correctEntryTimeAcceptsAnAmbiguousFallBackWallTime() = runTest {
        val db = FakeVisitSqliteConnection()
        // Fall-back morning: 2026-10-25, +02:00 before 01:00 UTC, +01:00
        // after — 02:30 local occurs twice that day.
        val clock = DstClock(Instant.parse("2026-10-24T22:30:00Z"),
            Instant.parse("2026-10-25T01:00:00Z"), 120, 60)
        val sessions = port(db, clock)
        val started = (sessions.start(VisitTarget.park("le-fleury")) as CatalogResult.Data).value
        // 2026-10-24T22:30:00Z = 00:30 local (+02:00) on 2026-10-25.
        val entry = (sessions.recordEntry(started.id, "la-warotte", "La Warotte",
            VisitEntryKind.RIDE, newGesture()) as CatalogResult.Data).value
        clock.instant = Instant.parse("2026-10-25T12:00:00Z")
        // 02:30 exists: the iteration settles on its first occurrence
        // (00:30 UTC, still at +02:00), whose wall time reads exactly
        // 02:30 — the round-trip guard accepts it.
        val corrected = (sessions.correctEntryTime(entry.id, 2, 30)
            as VisitCorrectionResult.Corrected).entry
        assertEquals(Instant.parse("2026-10-25T00:30:00Z"), corrected.occurredAtUtc)
        assertEquals("02:30", VisitLocalDate.timeOfDay(corrected.occurredAtUtc,
            clock.utcOffsetMinutesAt(corrected.occurredAtUtc)))
    }

    @Test fun recordEntryRefusedWithoutActiveSession() = runTest {
        val db = FakeVisitSqliteConnection()
        val clock = FakeClock()
        val sessions = port(db, clock)
        // Unknown session.
        assertEquals(CatalogResult.InvalidResponse, sessions.recordEntry(
            "11111111-2222-3333-4444-999999999999", "la-warotte", "La Warotte",
            VisitEntryKind.RIDE, newGesture()))
        assertEquals(CatalogResult.InvalidResponse,
            sessions.entries("11111111-2222-3333-4444-999999999999"))
        val started = (sessions.start(VisitTarget.park("le-fleury")) as CatalogResult.Data).value
        // Paused: refused for every kind, nothing written.
        sessions.pause(started.id)
        assertEquals(CatalogResult.InvalidResponse,
            sessions.recordEntry(started.id, "la-warotte", "La Warotte",
                VisitEntryKind.RIDE, newGesture()))
        assertEquals(CatalogResult.InvalidResponse,
            sessions.recordEntry(started.id, "le-restaurant", "Le Restaurant",
                VisitEntryKind.MEAL, newGesture()))
        assertEquals(0, SqliteVisitSessionStore(db).entryCount(started.id))
        // Finished: refused too; the journal stays readable afterwards.
        sessions.resume(started.id)
        val entry = (sessions.recordEntry(started.id, "la-warotte", "La Warotte",
            VisitEntryKind.RIDE, newGesture()) as CatalogResult.Data).value
        sessions.finish(started.id)
        assertEquals(CatalogResult.InvalidResponse,
            sessions.recordEntry(started.id, "la-warotte", "La Warotte",
                VisitEntryKind.RIDE, newGesture()))
        assertEquals(listOf(entry), (sessions.entries(started.id) as CatalogResult.Data).value)
        // Invalid identifiers are refused without any write.
        val db2 = FakeVisitSqliteConnection()
        val sessions2 = port(db2, clock)
        val started2 = (sessions2.start(VisitTarget.park("le-fleury")) as CatalogResult.Data).value
        assertEquals(CatalogResult.InvalidResponse,
            sessions2.recordEntry(started2.id, "", "La Warotte",
                VisitEntryKind.RIDE, newGesture()))
        assertEquals(CatalogResult.InvalidResponse,
            sessions2.recordEntry(started2.id, "la-warotte", "La Warotte",
                VisitEntryKind.RIDE, "not-a-uuid"))
        assertEquals(0, SqliteVisitSessionStore(db2).entryCount(started2.id))
    }

    @Test fun doubleStartCreatesExactlyOneSession() = runTest {
        val db = FakeVisitSqliteConnection()
        val sessions = port(db, FakeClock())
        val target = VisitTarget.park("le-fleury")
        val first = (sessions.start(target) as CatalogResult.Data).value
        assertEquals(VisitSessionState.ACTIVE, first.state)
        assertEquals("2026-12-19", first.localDate)
        assertEquals("Europe/Paris", first.timeZoneId)
        // Double tap / retry: same session returned, still one stored row.
        val second = (sessions.start(target) as CatalogResult.Data).value
        assertEquals(first.id, second.id)
        assertEquals(1, SqliteVisitSessionStore(db).count())
        // A draft left by a crash between creation and activation is
        // recovered and activated by the next explicit start, not duplicated.
        val db2 = FakeVisitSqliteConnection()
        val store2 = SqliteVisitSessionStore(db2)
        val draft = first.copy(state = VisitSessionState.DRAFT, startedAtUtc = null)
        store2.insert(draft)
        val recovered = (port(db2, FakeClock()).start(target) as CatalogResult.Data).value
        assertEquals(draft.id, recovered.id)
        assertEquals(VisitSessionState.ACTIVE, recovered.state)
        assertEquals(1, store2.count())
    }

    @Test fun unsupportedTargetCreatesNothing() = runTest {
        val db = FakeVisitSqliteConnection()
        val sessions = port(db, FakeClock())
        // Another park than the verified pack park.
        assertEquals(CatalogResult.InvalidResponse, sessions.start(VisitTarget.park("other-park")))
        // A non-park target kind, even with the right ID.
        assertEquals(CatalogResult.InvalidResponse, sessions.start(VisitTarget("item", "le-fleury")))
        assertEquals(0, SqliteVisitSessionStore(db).count())
        // A second, different target while one session is open is refused too.
        sessions.start(VisitTarget.park("le-fleury"))
        assertEquals(CatalogResult.InvalidResponse, sessions.start(VisitTarget.park("other-park")))
        assertEquals(1, SqliteVisitSessionStore(db).count())
    }

    @Test fun killAndRecoveryWithoutPackOrNetwork() = runTest {
        val db = FakeVisitSqliteConnection()
        val clock = FakeClock()
        val started = (port(db, clock).start(VisitTarget.park("le-fleury")) as CatalogResult.Data).value
        // "Kill": a brand new port/store instance over the same database
        // file content recovers the exact persisted session by local read.
        val recovered = (port(db, clock).current() as CatalogResult.Data).value
        assertEquals(started, recovered)
        val paused = (port(db, clock).pause(started.id) as CatalogResult.Data).value
        assertEquals(VisitSessionState.PAUSED, paused.state)
        assertEquals(paused, (port(db, clock).current() as CatalogResult.Data).value)
    }

    @Test fun transitionsArePersistedAndInvalidOnesRefused() = runTest {
        val db = FakeVisitSqliteConnection()
        val clock = FakeClock()
        val sessions = port(db, clock)
        val started = (sessions.start(VisitTarget.park("le-fleury")) as CatalogResult.Data).value
        // Resume an already active session and pause a draft-id are refused.
        assertEquals(CatalogResult.InvalidResponse, sessions.resume(started.id))
        assertEquals(CatalogResult.InvalidResponse, sessions.pause("11111111-2222-3333-4444-999999999999"))
        clock.instant = Instant.parse("2026-12-19T10:00:00Z")
        val paused = (sessions.pause(started.id) as CatalogResult.Data).value
        assertEquals(started.id, paused.id)
        clock.instant = Instant.parse("2026-12-19T11:00:00Z")
        val resumed = (sessions.resume(started.id) as CatalogResult.Data).value
        assertEquals(started.startedAtUtc, resumed.startedAtUtc)
        clock.instant = Instant.parse("2026-12-19T12:00:00Z")
        val finished = (sessions.finish(started.id) as CatalogResult.Data).value
        assertEquals(VisitSessionState.FINISHED, finished.state)
        assertNull((sessions.current() as CatalogResult.Data).value)
        // A finished session cannot move again; a new explicit start creates
        // a new session with a new stable ID.
        assertEquals(CatalogResult.InvalidResponse, sessions.pause(started.id))
        val next = (sessions.start(VisitTarget.park("le-fleury")) as CatalogResult.Data).value
        assertNotEquals(started.id, next.id)
        assertEquals(2, SqliteVisitSessionStore(db).count())
    }

    @Test fun noAutomaticFinishWhenTheLocalDayChanges() = runTest {
        // MOB-VIS-06: a visit forgotten overnight is NEVER finished by
        // the date change — it stays open, with its creation-day
        // snapshot, until the user explicitly finishes or resumes it.
        val db = FakeVisitSqliteConnection()
        val clock = FakeClock(Instant.parse("2026-12-19T21:00:00Z"), "Europe/Paris", 60)
        val sessions = port(db, clock)
        val started = (sessions.start(VisitTarget.park("le-fleury")) as CatalogResult.Data).value
        assertEquals("2026-12-19", started.localDate)
        // The next morning, two days later: still the same open session.
        clock.instant = Instant.parse("2026-12-21T08:00:00Z")
        val current = (sessions.current() as CatalogResult.Data).value
        assertEquals(started.id, current?.id)
        assertEquals(VisitSessionState.ACTIVE, current?.state)
        assertEquals("2026-12-19", current?.localDate)
        assertNull(current?.finishedAtUtc)
        // And it still blocks a new start (single open session): the
        // forgotten visit must be dealt with explicitly, never replaced.
        val again = (sessions.start(VisitTarget.park("le-fleury")) as CatalogResult.Data).value
        assertEquals(started.id, again.id)
        assertEquals(1, SqliteVisitSessionStore(db).count())
    }

    @Test fun reopenReturnsTheSameFinishedSessionWithItsJournal() = runTest {
        val db = FakeVisitSqliteConnection()
        val clock = FakeClock()
        val sessions = port(db, clock)
        val started = (sessions.start(VisitTarget.park("le-fleury")) as CatalogResult.Data).value
        sessions.recordEntry(started.id, "la-warotte", "La Warotte",
            VisitEntryKind.RIDE, newGesture())
        sessions.recordEntry(started.id, "le-bar", "Le Bar",
            VisitEntryKind.MEAL, newGesture())
        clock.instant = Instant.parse("2026-12-19T17:00:00Z")
        val finished = (sessions.finish(started.id) as CatalogResult.Data).value
        assertNull((sessions.current() as CatalogResult.Data).value)
        // The carnet lists the finished visit, and its journal stays
        // readable while closed to correction (IMP-030 rule).
        assertEquals(listOf(finished), (sessions.finishedSessions() as CatalogResult.Data).value)
        assertEquals(2, (sessions.entries(started.id) as CatalogResult.Data).value.size)
        // Reopening returns the SAME session: same ID, no new row, the
        // original start stamp kept, the finish stamp cleared.
        clock.instant = Instant.parse("2026-12-19T18:00:00Z")
        val reopened = (sessions.reopen(started.id) as CatalogResult.Data).value
        assertEquals(started.id, reopened.id)
        assertEquals(VisitSessionState.ACTIVE, reopened.state)
        assertEquals(started.startedAtUtc, reopened.startedAtUtc)
        assertNull(reopened.finishedAtUtc)
        assertEquals(1, SqliteVisitSessionStore(db).count())
        assertEquals(reopened, (sessions.current() as CatalogResult.Data).value)
        assertEquals(emptyList(), (sessions.finishedSessions() as CatalogResult.Data).value)
        // The journal survived the round trip and records again.
        assertEquals(2, (sessions.entries(started.id) as CatalogResult.Data).value.size)
        sessions.recordEntry(started.id, "la-warotte", "La Warotte",
            VisitEntryKind.RIDE, newGesture())
        assertEquals(3, (sessions.entries(started.id) as CatalogResult.Data).value.size)
    }

    @Test fun reopenIsRefusedForOpenUnknownOrBlockedByAnotherOpenSession() = runTest {
        val db = FakeVisitSqliteConnection()
        val clock = FakeClock()
        val sessions = port(db, clock)
        val first = (sessions.start(VisitTarget.park("le-fleury")) as CatalogResult.Data).value
        // An open session cannot be "reopened"; an unknown ID neither.
        assertEquals(CatalogResult.InvalidResponse, sessions.reopen(first.id))
        assertEquals(CatalogResult.InvalidResponse,
            sessions.reopen("11111111-2222-3333-4444-999999999999"))
        clock.instant = Instant.parse("2026-12-19T17:00:00Z")
        sessions.finish(first.id)
        // A new visit starts the next day; reopening the old one while
        // it is open is refused and changes nothing.
        clock.instant = Instant.parse("2026-12-20T09:00:00Z")
        val second = (sessions.start(VisitTarget.park("le-fleury")) as CatalogResult.Data).value
        assertEquals(CatalogResult.InvalidResponse, sessions.reopen(first.id))
        assertEquals(second, (sessions.current() as CatalogResult.Data).value)
        assertEquals(listOf(first.id),
            (sessions.finishedSessions() as CatalogResult.Data).value.map { it.id })
        assertEquals(2, SqliteVisitSessionStore(db).count())
    }

    @Test fun finishedSessionsAreMostRecentlyFinishedFirst() = runTest {
        val db = FakeVisitSqliteConnection()
        val clock = FakeClock()
        val sessions = port(db, clock)
        val first = (sessions.start(VisitTarget.park("le-fleury")) as CatalogResult.Data).value
        clock.instant = Instant.parse("2026-12-19T17:00:00Z")
        sessions.finish(first.id)
        clock.instant = Instant.parse("2026-12-20T09:00:00Z")
        val second = (sessions.start(VisitTarget.park("le-fleury")) as CatalogResult.Data).value
        clock.instant = Instant.parse("2026-12-20T18:00:00Z")
        sessions.finish(second.id)
        assertEquals(listOf(second.id, first.id),
            (sessions.finishedSessions() as CatalogResult.Data).value.map { it.id })
    }

    @Test fun dayAndTimeZoneChangeSnapshotAtCreation() = runTest {
        val db = FakeVisitSqliteConnection()
        // 23:30 UTC at +01:00 is already 20 December locally.
        val clock = FakeClock(Instant.parse("2026-12-19T23:30:00Z"), "Europe/Paris", 60)
        val sessions = port(db, clock)
        val started = (sessions.start(VisitTarget.park("le-fleury")) as CatalogResult.Data).value
        assertEquals("2026-12-20", started.localDate)
        assertEquals("Europe/Paris", started.timeZoneId)
        // Travelling west afterwards changes neither the stored date nor the
        // stored zone of the running session (snapshot, no silent rewrite,
        // and no automatic finish on a date change).
        clock.zone = "America/New_York"
        clock.offsetMinutes = -300
        clock.instant = Instant.parse("2026-12-20T05:00:00Z")
        val current = (sessions.current() as CatalogResult.Data).value
        assertEquals("2026-12-20", current?.localDate)
        assertEquals("Europe/Paris", current?.timeZoneId)
        assertEquals(VisitSessionState.ACTIVE, current?.state)
        // After an explicit finish, a new session snapshots the new zone/day:
        // 05:00 UTC at -05:00 is still 20 December locally.
        sessions.finish(started.id)
        val next = (sessions.start(VisitTarget.park("le-fleury")) as CatalogResult.Data).value
        assertEquals("America/New_York", next.timeZoneId)
        assertEquals("2026-12-20", next.localDate)
        assertTrue(next.id != started.id)
    }
}
