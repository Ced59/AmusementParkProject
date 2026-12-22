package apf.mobile.infrastructure.visit

import apf.mobile.application.CatalogResult
import apf.mobile.application.VisitClock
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

    private var sequence = 0
    private fun newId(): String = "11111111-2222-3333-4444-" + (++sequence).toString().padStart(12, '0')

    private fun port(db: FakeVisitSqliteConnection, clock: FakeClock, park: String = "le-fleury") =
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

    @Test fun migrationFromEmptyV0CreatesV2Schema() = runTest {
        val db = FakeVisitSqliteConnection()
        assertEquals(0, db.userVersion)
        val sessions = port(db, FakeClock())
        assertEquals(2, db.userVersion)
        assertEquals(SqliteVisitSessionStore.APPLICATION_ID, db.applicationId)
        assertNull((sessions.current() as CatalogResult.Data).value)
        // Reopening an already migrated database is a no-op.
        port(db, FakeClock())
        assertEquals(2, db.userVersion)
    }

    @Test fun migrationV1ToV2PreservesTheSession() = runTest {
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
        assertEquals(2, db.userVersion)
        val recovered = (sessions.current() as CatalogResult.Data).value
        assertEquals("11111111-2222-3333-4444-000000000001", recovered?.id)
        assertEquals(VisitSessionState.ACTIVE, recovered?.state)
        // The migrated session starts with an empty journal.
        assertEquals(emptyList(), (sessions.rides(recovered!!.id) as CatalogResult.Data).value)
    }

    private var gestureSequence = 0
    private fun newGesture(): String =
        "22222222-3333-4444-5555-" + (++gestureSequence).toString().padStart(12, '0')

    @Test fun ridesAreCommittedBeforeReturnAndSurviveKill() = runTest {
        val db = FakeVisitSqliteConnection()
        val clock = FakeClock()
        val sessions = port(db, clock)
        val started = (sessions.start(VisitTarget.park("le-fleury")) as CatalogResult.Data).value
        val gesture = newGesture()
        val ride = (sessions.recordRide(started.id, "la-warotte", "La Warotte", gesture)
            as CatalogResult.Data).value
        assertEquals(started.id, ride.sessionId)
        assertEquals("la-warotte", ride.itemId)
        assertEquals(clock.instant, ride.occurredAtUtc)
        // Kill: a brand new port over the same database content reads the
        // committed occurrence back, with its name snapshot intact.
        val recovered = (port(db, clock).rides(started.id) as CatalogResult.Data).value
        assertEquals(listOf(ride), recovered)
        assertEquals("La Warotte", recovered.single().itemName)
    }

    @Test fun sameGestureReplayedCountsOnceDistinctGesturesCountTwice() = runTest {
        val db = FakeVisitSqliteConnection()
        val sessions = port(db, FakeClock())
        val started = (sessions.start(VisitTarget.park("le-fleury")) as CatalogResult.Data).value
        val gesture = newGesture()
        val first = (sessions.recordRide(started.id, "la-warotte", "La Warotte", gesture)
            as CatalogResult.Data).value
        // Replay of the SAME gesture (recomposition / double dispatch):
        // the stored occurrence comes back, no second ride is counted.
        val replay = (sessions.recordRide(started.id, "la-warotte", "La Warotte", gesture)
            as CatalogResult.Data).value
        assertEquals(first.id, replay.id)
        assertEquals(1, SqliteVisitSessionStore(db).rideCount(started.id))
        // A new gesture is a new intentional tap: a second ride counts.
        val second = (sessions.recordRide(started.id, "la-warotte", "La Warotte", newGesture())
            as CatalogResult.Data).value
        assertNotEquals(first.id, second.id)
        assertEquals(2, SqliteVisitSessionStore(db).rideCount(started.id))
        assertEquals(listOf(first, second),
            (sessions.rides(started.id) as CatalogResult.Data).value)
    }

    @Test fun undoRemovesExactlyTheTargetedOccurrence() = runTest {
        val db = FakeVisitSqliteConnection()
        val sessions = port(db, FakeClock())
        val started = (sessions.start(VisitTarget.park("le-fleury")) as CatalogResult.Data).value
        val first = (sessions.recordRide(started.id, "la-warotte", "La Warotte", newGesture())
            as CatalogResult.Data).value
        val second = (sessions.recordRide(started.id, "la-warotte", "La Warotte", newGesture())
            as CatalogResult.Data).value
        val removed = (sessions.undoRide(first.id) as CatalogResult.Data).value
        assertEquals(first, removed)
        // The other occurrence of the same item is untouched.
        assertEquals(listOf(second), (sessions.rides(started.id) as CatalogResult.Data).value)
        // Undoing an unknown (or already removed) ID is refused.
        assertEquals(CatalogResult.InvalidResponse, sessions.undoRide(first.id))
        assertEquals(CatalogResult.InvalidResponse,
            sessions.undoRide("11111111-2222-3333-4444-999999999999"))
        assertEquals(1, SqliteVisitSessionStore(db).rideCount(started.id))
    }

    @Test fun recordRideRefusedWithoutActiveSession() = runTest {
        val db = FakeVisitSqliteConnection()
        val clock = FakeClock()
        val sessions = port(db, clock)
        // Unknown session.
        assertEquals(CatalogResult.InvalidResponse, sessions.recordRide(
            "11111111-2222-3333-4444-999999999999", "la-warotte", "La Warotte", newGesture()))
        assertEquals(CatalogResult.InvalidResponse,
            sessions.rides("11111111-2222-3333-4444-999999999999"))
        val started = (sessions.start(VisitTarget.park("le-fleury")) as CatalogResult.Data).value
        // Paused: refused, nothing written.
        sessions.pause(started.id)
        assertEquals(CatalogResult.InvalidResponse,
            sessions.recordRide(started.id, "la-warotte", "La Warotte", newGesture()))
        assertEquals(0, SqliteVisitSessionStore(db).rideCount(started.id))
        // Finished: refused too; the journal stays readable afterwards.
        sessions.resume(started.id)
        val ride = (sessions.recordRide(started.id, "la-warotte", "La Warotte", newGesture())
            as CatalogResult.Data).value
        sessions.finish(started.id)
        assertEquals(CatalogResult.InvalidResponse,
            sessions.recordRide(started.id, "la-warotte", "La Warotte", newGesture()))
        assertEquals(listOf(ride), (sessions.rides(started.id) as CatalogResult.Data).value)
        // Invalid identifiers are refused without any write.
        val db2 = FakeVisitSqliteConnection()
        val sessions2 = port(db2, clock)
        val started2 = (sessions2.start(VisitTarget.park("le-fleury")) as CatalogResult.Data).value
        assertEquals(CatalogResult.InvalidResponse,
            sessions2.recordRide(started2.id, "", "La Warotte", newGesture()))
        assertEquals(CatalogResult.InvalidResponse,
            sessions2.recordRide(started2.id, "la-warotte", "La Warotte", "not-a-uuid"))
        assertEquals(0, SqliteVisitSessionStore(db2).rideCount(started2.id))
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
