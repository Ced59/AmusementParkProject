package apf.mobile.infrastructure.visit

import apf.mobile.application.CatalogResult
import apf.mobile.application.VisitClock
import apf.mobile.application.VisitCorrectionResult
import apf.mobile.application.VisitStorageBlockReason
import apf.mobile.domain.VisitEntryKind
import apf.mobile.domain.VisitSessionState
import apf.mobile.domain.VisitTarget
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Instant

/**
 * IMP-032 (MOB-VIS-08, MOB-OPS-03): integrity and restoration of the
 * local visit sessions, proven by fault injection on the fake
 * connection — the same scenarios the fiche names: a database written
 * by a newer build (downgrade of the app), a damaged database image, a
 * foreign file, a write failure at the exact commit (disk full), and a
 * process death between two port instances over the same durable data.
 * In every refusal the stored data must be left STRICTLY untouched:
 * no migration down, no partial write, no automatic reset.
 */
class SqliteVisitSessionsIntegrityTest {
    private class FakeClock(
        var instant: Instant = Instant.parse("2026-12-19T09:00:00Z"),
    ) : VisitClock {
        override fun now(): Instant = instant
        override fun timeZoneId(): String = "Europe/Paris"
        override fun utcOffsetMinutesAt(instant: Instant): Int = 60
    }

    private var sequence = 0
    private fun newId(): String = "11111111-2222-3333-4444-" + (++sequence).toString().padStart(12, '0')

    // Gesture IDs are UUID-shaped in production and the domain
    // validates that format: a literal like "gesture-1" is refused
    // before any write, which is exactly the trap this helper avoids
    // (same convention as SqliteVisitSessionsTest.newGesture).
    private var gestureSequence = 0
    private fun newGesture(): String =
        "22222222-3333-4444-5555-" + (++gestureSequence).toString().padStart(12, '0')

    private fun port(db: FakeVisitSqliteConnection, clock: VisitClock = FakeClock()) =
        SqliteVisitSessions(SqliteVisitSessionStore(db), clock, ::newId, "le-fleury")

    /** A durable v3 database holding one finished session with one
     * journal entry, built through the real store so its rows are
     * exactly what production writes. */
    private suspend fun seededDatabase(): FakeVisitSqliteConnection {
        val db = FakeVisitSqliteConnection()
        val sessions = port(db)
        val started = sessions.start(VisitTarget.park("le-fleury"))
        val session = (started as CatalogResult.Data).value
        val seeded = sessions.recordEntry(session.id, "rhaegal", "Rhaegal", VisitEntryKind.RIDE, newGesture())
        check(seeded is CatalogResult.Data) { "seed_entry_refused" }
        sessions.finish(session.id)
        return db
    }

    @Test fun newerSchemaIsRefusedAsNewerSchemaAndLeftStrictlyUntouched() = runTest {
        val db = seededDatabase()
        val sessionsBefore = db.rows.map { it.toList() }
        val journalBefore = db.journalRows.map { it.toList() }
        // A newer build has since raised the schema: this build is now
        // the rollback meeting a database it must not touch.
        db.userVersion = 4
        val failure = assertFailsWith<VisitStorageBlockedException> { SqliteVisitSessionStore(db) }
        assertEquals(VisitStorageBlockReason.NEWER_SCHEMA, failure.reason)
        assertEquals(4, db.userVersion)
        assertEquals(sessionsBefore, db.rows.map { it.toList() })
        assertEquals(journalBefore, db.journalRows.map { it.toList() })
    }

    @Test fun failedIntegrityCheckIsRefusedAsDamagedAndLeftStrictlyUntouched() = runTest {
        val db = seededDatabase()
        val sessionsBefore = db.rows.map { it.toList() }
        val journalBefore = db.journalRows.map { it.toList() }
        db.quickCheckResult = "*** in database main ***\ncorrupted"
        val failure = assertFailsWith<VisitStorageBlockedException> { SqliteVisitSessionStore(db) }
        assertEquals(VisitStorageBlockReason.DAMAGED, failure.reason)
        assertEquals(sessionsBefore, db.rows.map { it.toList() })
        assertEquals(journalBefore, db.journalRows.map { it.toList() })
    }

    @Test fun foreignApplicationIdIsRefusedAsDamaged() = runTest {
        val db = seededDatabase()
        db.applicationId = 42
        val failure = assertFailsWith<VisitStorageBlockedException> { SqliteVisitSessionStore(db) }
        assertEquals(VisitStorageBlockReason.DAMAGED, failure.reason)
    }

    @Test fun writeFailureDuringRecordLosesNothingAndRecoversWhenItClears() = runTest {
        val db = FakeVisitSqliteConnection()
        val sessions = port(db)
        val session = (sessions.start(VisitTarget.park("le-fleury")) as CatalogResult.Data).value
        val first = sessions.recordEntry(session.id, "rhaegal", "Rhaegal", VisitEntryKind.RIDE, newGesture())
        assertTrue(first is CatalogResult.Data)
        // Disk full at the exact journal insert: the mutation refuses,
        // the transaction rolls back, the committed entry survives and
        // no half-written duplicate appears.
        val mealGesture = newGesture()
        db.executeFailure = { sql -> sql.startsWith("INSERT INTO visit_journal") }
        val refused = sessions.recordEntry(session.id, "le-bar", "Le Bar", VisitEntryKind.MEAL, mealGesture)
        assertEquals(CatalogResult.InvalidResponse, refused)
        val store = SqliteVisitSessionStore(db)
        assertEquals(1, store.entryCount(session.id))
        // The failure clears (space freed): the very same gesture now
        // commits exactly once — the refusal wrote nothing, so the
        // retry is not a duplicate either.
        db.executeFailure = null
        val retried = sessions.recordEntry(session.id, "le-bar", "Le Bar", VisitEntryKind.MEAL, mealGesture)
        assertTrue(retried is CatalogResult.Data)
        assertEquals(2, store.entryCount(session.id))
    }

    @Test fun writeFailureDuringStartLeavesNoPhantomSession() = runTest {
        val db = FakeVisitSqliteConnection()
        val sessions = port(db)
        db.executeFailure = { sql -> sql.startsWith("INSERT INTO visit_session") }
        val refused = sessions.start(VisitTarget.park("le-fleury"))
        assertEquals(CatalogResult.InvalidResponse, refused)
        db.executeFailure = null
        // A fresh port over the same durable data (the process restarted
        // after the failure) recovers NOTHING: the failed start was
        // never announced and never persisted.
        val revived = port(db)
        assertNull((revived.current() as CatalogResult.Data).value)
        assertEquals(0, SqliteVisitSessionStore(db).count())
    }

    @Test fun restartRestoresTheExactCommittedStateWithoutLossOrDuplication() = runTest {
        val db = FakeVisitSqliteConnection()
        val clock = FakeClock()
        val first = port(db, clock)
        // One finished visit with two entries (the carnet)…
        val finished = (first.start(VisitTarget.park("le-fleury")) as CatalogResult.Data).value
        first.recordEntry(finished.id, "rhaegal", "Rhaegal", VisitEntryKind.RIDE, newGesture())
        first.recordEntry(finished.id, "le-bar", "Le Bar", VisitEntryKind.MEAL, newGesture())
        first.finish(finished.id)
        val finishedEntries = (first.entries(finished.id) as CatalogResult.Data).value
        // …and one visit still in progress, paused, with one entry.
        val open = (first.start(VisitTarget.park("le-fleury")) as CatalogResult.Data).value
        val openGesture = newGesture()
        first.recordEntry(open.id, "rhaegal", "Rhaegal", VisitEntryKind.RIDE, openGesture)
        first.pause(open.id)
        val openEntries = (first.entries(open.id) as CatalogResult.Data).value

        // Process death / device reboot: brand-new store and port over
        // the SAME durable database. Everything committed comes back
        // exactly — same sessions, same states, same journals, no entry
        // lost, none duplicated.
        val revived = port(db, clock)
        val restoredOpen = (revived.current() as CatalogResult.Data).value
        assertEquals(open.id, restoredOpen?.id)
        assertEquals(VisitSessionState.PAUSED, restoredOpen?.state)
        assertEquals(openEntries, (revived.entries(open.id) as CatalogResult.Data).value)
        val carnet = (revived.finishedSessions() as CatalogResult.Data).value
        assertEquals(listOf(finished.id), carnet.map { it.id })
        assertEquals(finishedEntries, (revived.entries(finished.id) as CatalogResult.Data).value)
        val store = SqliteVisitSessionStore(db)
        assertEquals(2, store.count())
        assertEquals(2, store.entryCount(finished.id))
        assertEquals(1, store.entryCount(open.id))
        // Replaying an already committed gesture after the restart
        // still counts once (the durable dedup survives the kill).
        val replay = revived.recordEntry(open.id, "rhaegal", "Rhaegal", VisitEntryKind.RIDE, openGesture)
        assertEquals(CatalogResult.InvalidResponse, replay) // paused: refused, and still no duplicate
        revived.resume(open.id)
        val replayed = revived.recordEntry(open.id, "rhaegal", "Rhaegal", VisitEntryKind.RIDE, openGesture)
        assertTrue(replayed is CatalogResult.Data)
        assertEquals(1, store.entryCount(open.id))
    }

    @Test fun blockedPortRefusesEverythingAndReportsItsReason() = runTest {
        val blocked = BlockedVisitSessions(FakeClock(), VisitStorageBlockReason.NEWER_SCHEMA)
        assertEquals(VisitStorageBlockReason.NEWER_SCHEMA, blocked.storageBlockReason())
        assertEquals(CatalogResult.InvalidResponse, blocked.current())
        assertEquals(CatalogResult.InvalidResponse, blocked.start(VisitTarget.park("le-fleury")))
        assertEquals(CatalogResult.InvalidResponse, blocked.pause("any"))
        assertEquals(CatalogResult.InvalidResponse, blocked.finish("any"))
        assertEquals(CatalogResult.InvalidResponse, blocked.reopen("any"))
        assertEquals(CatalogResult.InvalidResponse, blocked.finishedSessions())
        assertEquals(CatalogResult.InvalidResponse,
            blocked.recordEntry("any", "item", "Item", VisitEntryKind.RIDE, newGesture()))
        assertEquals(CatalogResult.InvalidResponse, blocked.removeEntry("any"))
        assertEquals(CatalogResult.InvalidResponse, blocked.entries("any"))
        assertEquals(VisitCorrectionResult.Refused, blocked.correctEntryTime("any", 10, 30))
        // The clock still answers: date derivations keep one source
        // even while storage is blocked.
        assertEquals(Instant.parse("2026-12-19T09:00:00Z"), blocked.now())
    }
}
