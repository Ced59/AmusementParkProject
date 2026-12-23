package apf.mobile.presentation.features.visit

import apf.mobile.application.CatalogResult
import apf.mobile.application.VisitSessions
import apf.mobile.domain.VisitEntryKind
import apf.mobile.domain.VisitJournalEntry
import apf.mobile.domain.VisitLocalDate
import apf.mobile.domain.VisitSession
import apf.mobile.domain.VisitSessionState
import apf.mobile.domain.VisitTarget
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Instant

class VisitSessionStateHolderTest {
    private class Port : VisitSessions {
        var starts = 0
        var session: VisitSession? = null
        var fail = false
        override suspend fun current(): CatalogResult<VisitSession?> =
            if (fail) CatalogResult.InvalidResponse else CatalogResult.Data(session)
        override suspend fun start(target: VisitTarget): CatalogResult<VisitSession> {
            if (fail) return CatalogResult.InvalidResponse
            starts++
            val current = session
            if (current != null) return CatalogResult.Data(current)
            val created = VisitSession(
                "11111111-2222-3333-4444-555555555555", target, VisitSessionState.ACTIVE,
                "2026-12-19", "Europe/Paris",
                Instant.parse("2026-12-19T09:00:00Z"), Instant.parse("2026-12-19T09:00:00Z"),
                startedAtUtc = Instant.parse("2026-12-19T09:00:00Z"))
            session = created
            return CatalogResult.Data(created)
        }
        override suspend fun pause(sessionId: String): CatalogResult<VisitSession> = move(sessionId, VisitSessionState.PAUSED)
        override suspend fun resume(sessionId: String): CatalogResult<VisitSession> = move(sessionId, VisitSessionState.ACTIVE)
        override suspend fun finish(sessionId: String): CatalogResult<VisitSession> = move(sessionId, VisitSessionState.FINISHED)
        val entryStore = mutableListOf<VisitJournalEntry>()
        private var entrySequence = 0
        var entryInstant: Instant = Instant.parse("2026-12-19T10:00:00Z")
        override suspend fun recordEntry(sessionId: String, itemId: String, itemName: String,
                                         kind: VisitEntryKind,
                                         gestureId: String): CatalogResult<VisitJournalEntry> {
            if (fail) return CatalogResult.InvalidResponse
            val current = session?.takeIf { it.id == sessionId } ?: return CatalogResult.InvalidResponse
            if (current.state != VisitSessionState.ACTIVE) return CatalogResult.InvalidResponse
            entryStore.firstOrNull { it.sessionId == sessionId && it.gestureId == gestureId }
                ?.let { return CatalogResult.Data(it) }
            val entry = VisitJournalEntry(
                "11111111-2222-3333-4444-" + (++entrySequence).toString().padStart(12, '0'),
                sessionId, itemId, itemName, kind, entryInstant, gestureId)
            entryStore += entry
            return CatalogResult.Data(entry)
        }
        override suspend fun removeEntry(entryId: String): CatalogResult<VisitJournalEntry> {
            if (fail) return CatalogResult.InvalidResponse
            val entry = entryStore.firstOrNull { it.id == entryId } ?: return CatalogResult.InvalidResponse
            entryStore -= entry
            return CatalogResult.Data(entry)
        }
        override suspend fun correctEntryTime(entryId: String, hour: Int,
                                              minute: Int): CatalogResult<VisitJournalEntry> {
            if (fail) return CatalogResult.InvalidResponse
            if (hour !in 0..23 || minute !in 0..59) return CatalogResult.InvalidResponse
            val entry = entryStore.firstOrNull { it.id == entryId } ?: return CatalogResult.InvalidResponse
            val offset = localUtcOffsetMinutesAt(entry.occurredAtUtc)
            val corrected = entry.copy(occurredAtUtc = VisitLocalDate.atTimeOfDay(
                VisitLocalDate.of(entry.occurredAtUtc, offset), hour, minute, offset))
            entryStore[entryStore.indexOf(entry)] = corrected
            return CatalogResult.Data(corrected)
        }
        override suspend fun entries(sessionId: String): CatalogResult<List<VisitJournalEntry>> {
            if (fail) return CatalogResult.InvalidResponse
            if (session?.id != sessionId) return CatalogResult.InvalidResponse
            return CatalogResult.Data(entryStore.filter { it.sessionId == sessionId }
                .sortedBy { it.occurredAtUtc })
        }
        override fun localUtcOffsetMinutesAt(instant: Instant): Int = 60
        private fun move(id: String, next: VisitSessionState): CatalogResult<VisitSession> {
            if (fail) return CatalogResult.InvalidResponse
            val current = session?.takeIf { it.id == id } ?: return CatalogResult.InvalidResponse
            val moved = current.transitionTo(next, Instant.parse("2026-12-19T10:00:00Z"))
                ?: return CatalogResult.InvalidResponse
            session = moved
            return CatalogResult.Data(moved)
        }
    }

    @Test fun loadCreatesNothingAndRecoversPersistedSession() = runTest {
        val port = Port()
        val holder = VisitSessionStateHolder(port, VisitTarget.park("le-fleury"), this)
        holder.load()
        assertTrue(holder.state.value.loaded)
        assertNull(holder.state.value.session)
        assertEquals(0, port.starts)
        // A session persisted before a "kill" is shown by a fresh holder.
        port.start(VisitTarget.park("le-fleury"))
        val revived = VisitSessionStateHolder(port, VisitTarget.park("le-fleury"), this)
        revived.load()
        assertEquals(port.session, revived.state.value.session)
        assertEquals(1, port.starts)
        holder.close()
        revived.close()
    }

    @Test fun failedLoadDoesNotLatchAndRetryRecoversTheSession() = runTest {
        // IMP-028 review: the holder now lives for the whole shell, so a
        // transient read failure must not latch `loaded` — a later load()
        // on the same instance retries and recovers the session.
        val port = Port()
        port.start(VisitTarget.park("le-fleury"))
        port.fail = true
        val holder = VisitSessionStateHolder(port, VisitTarget.park("le-fleury"), this)
        holder.load()
        assertTrue(holder.state.value.failed)
        assertFalse(holder.state.value.loaded)
        assertNull(holder.state.value.session)
        port.fail = false
        holder.load()
        assertTrue(holder.state.value.loaded)
        assertFalse(holder.state.value.failed)
        assertEquals(port.session, holder.state.value.session)
        assertEquals(1, port.starts)
        holder.close()
    }

    @Test fun recoveredSessionIsManageableWithoutAnyStartOrPack() = runTest {
        // Finding IMP-027 review: an existing session must stay reachable
        // and manageable (pause/resume/finish) through a fresh holder whose
        // only inputs are the port and the park target — no pack summary,
        // no open() of any pack, and crucially no start() call, so the
        // recovery path can never create a session by accident.
        val port = Port()
        port.start(VisitTarget.park("le-fleury"))
        assertEquals(1, port.starts)
        val revived = VisitSessionStateHolder(port, VisitTarget.park("le-fleury"), this)
        revived.load()
        assertEquals(VisitSessionState.ACTIVE, revived.state.value.session?.state)
        revived.pause()
        assertEquals(VisitSessionState.PAUSED, revived.state.value.session?.state)
        revived.resume()
        assertEquals(VisitSessionState.ACTIVE, revived.state.value.session?.state)
        revived.finish()
        assertNull(revived.state.value.session)
        assertEquals(VisitSessionState.FINISHED, port.session?.state)
        // Recovery and management created nothing: still exactly one start.
        assertEquals(1, port.starts)
        revived.close()
    }

    @Test fun doubleStartTapCreatesOneSession() = runTest {
        val port = Port()
        val holder = VisitSessionStateHolder(port, VisitTarget.park("le-fleury"), this)
        holder.load()
        holder.start()
        holder.start()
        holder.start()
        assertEquals(1, port.starts)
        assertEquals(VisitSessionState.ACTIVE, holder.state.value.session?.state)
        holder.close()
    }

    @Test fun recordEntryAnnouncesOnlyAfterCommitAndUndoRemovesTheExactEntry() = runTest {
        val port = Port()
        var gestures = 0
        val holder = VisitSessionStateHolder(port, VisitTarget.park("le-fleury"), this) {
            "33333333-4444-5555-6666-" + (++gestures).toString().padStart(12, '0')
        }
        holder.load()
        holder.start()
        holder.recordEntry("la-warotte", "La Warotte", VisitEntryKind.RIDE)
        assertEquals(1, holder.state.value.rideCount)
        assertEquals(1, holder.state.value.ridesOf("la-warotte").size)
        // A second intentional tap is a second gesture: a second ride.
        holder.recordEntry("la-warotte", "La Warotte", VisitEntryKind.RIDE)
        assertEquals(2, holder.state.value.rideCount)
        val firstRideId = holder.state.value.ridesOf("la-warotte").first().id
        // Undo removes the LATEST entry of the item, by exact ID.
        holder.undoLastEntry("la-warotte")
        assertEquals(1, holder.state.value.rideCount)
        assertEquals(firstRideId, holder.state.value.ridesOf("la-warotte").single().id)
        assertEquals(1, port.entryStore.size)
        holder.close()
    }

    @Test fun nonRideEntriesNeverInflateTheRideCounter() = runTest {
        val port = Port()
        var gestures = 0
        val holder = VisitSessionStateHolder(port, VisitTarget.park("le-fleury"), this) {
            "33333333-4444-5555-6666-" + (++gestures).toString().padStart(12, '0')
        }
        holder.load()
        holder.start()
        holder.recordEntry("la-warotte", "La Warotte", VisitEntryKind.RIDE)
        holder.recordEntry("le-restaurant", "Le Restaurant", VisitEntryKind.MEAL)
        holder.recordEntry("les-toilettes", "Les Toilettes", VisitEntryKind.SERVICE)
        holder.recordEntry("le-spectacle", "Le Spectacle", VisitEntryKind.SHOW)
        // Four journal entries, exactly ONE ride (MOB-VIS-04): a meal, a
        // service and a show are recorded with their own type and never
        // counted as rides.
        assertEquals(4, holder.state.value.entryCount)
        assertEquals(1, holder.state.value.rideCount)
        assertEquals(VisitEntryKind.SERVICE,
            holder.state.value.entriesOf("les-toilettes").single().kind)
        holder.close()
    }

    @Test fun recordEntryFailureKeepsCountersAndPausedSessionRecordsNothing() = runTest {
        val port = Port()
        var gestures = 0
        val holder = VisitSessionStateHolder(port, VisitTarget.park("le-fleury"), this) {
            "33333333-4444-5555-6666-" + (++gestures).toString().padStart(12, '0')
        }
        holder.load()
        holder.start()
        holder.recordEntry("la-warotte", "La Warotte", VisitEntryKind.RIDE)
        assertEquals(1, holder.state.value.rideCount)
        // Port failure: no optimistic increment, shown journal unchanged.
        port.fail = true
        holder.recordEntry("la-warotte", "La Warotte", VisitEntryKind.RIDE)
        assertTrue(holder.state.value.failed)
        assertEquals(1, holder.state.value.rideCount)
        assertEquals(1, port.entryStore.size)
        port.fail = false
        // Paused session: the holder refuses before calling the port.
        holder.pause()
        holder.recordEntry("la-warotte", "La Warotte", VisitEntryKind.RIDE)
        assertEquals(1, port.entryStore.size)
        assertEquals(1, holder.state.value.rideCount)
        holder.close()
    }

    @Test fun journalCorrectionAndDeletionKeepTimelineAndCountersInAgreement() = runTest {
        val port = Port()
        var gestures = 0
        val holder = VisitSessionStateHolder(port, VisitTarget.park("le-fleury"), this) {
            "33333333-4444-5555-6666-" + (++gestures).toString().padStart(12, '0')
        }
        holder.load()
        holder.start()
        port.entryInstant = Instant.parse("2026-12-19T09:00:00Z")
        holder.recordEntry("la-warotte", "La Warotte", VisitEntryKind.RIDE)
        port.entryInstant = Instant.parse("2026-12-19T10:00:00Z")
        holder.recordEntry("le-restaurant", "Le Restaurant", VisitEntryKind.MEAL)
        assertEquals(2, holder.state.value.entryCount)
        val meal = holder.state.value.entriesOf("le-restaurant").single()
        // Correct the meal to 09:30 local (+01:00) = 08:30 UTC: it moves
        // BEFORE the ride in the shown timeline (MOB-VIS-05).
        holder.correctEntryTime(meal.id, 9, 30)
        assertEquals(Instant.parse("2026-12-19T08:30:00Z"),
            holder.state.value.entriesOf("le-restaurant").single().occurredAtUtc)
        assertEquals(meal.id, holder.state.value.entries.first().id)
        assertEquals(1, holder.state.value.rideCount)
        // Delete the ride entry by its exact ID: counters follow at once.
        val ride = holder.state.value.ridesOf("la-warotte").single()
        holder.removeEntry(ride.id)
        assertEquals(1, holder.state.value.entryCount)
        assertEquals(0, holder.state.value.rideCount)
        assertEquals(1, port.entryStore.size)
        // A failed correction leaves the shown journal untouched.
        port.fail = true
        holder.correctEntryTime(meal.id, 12, 0)
        assertTrue(holder.state.value.failed)
        assertEquals(Instant.parse("2026-12-19T08:30:00Z"),
            holder.state.value.entriesOf("le-restaurant").single().occurredAtUtc)
        // A refused correction raises the dedicated future flag (the
        // panel shows the dedicated future message); the next successful
        // correction clears it.
        assertTrue(holder.state.value.correctionInFuture)
        port.fail = false
        holder.correctEntryTime(meal.id, 9, 0)
        assertFalse(holder.state.value.correctionInFuture)
        assertFalse(holder.state.value.failed)
        holder.close()
    }

    @Test fun loadRecoversCommittedEntriesAfterKill() = runTest {
        val port = Port()
        port.start(VisitTarget.park("le-fleury"))
        val session = assertNotNull(port.session)
        port.recordEntry(session.id, "la-warotte", "La Warotte", VisitEntryKind.RIDE,
            "33333333-4444-5555-6666-000000000001")
        port.recordEntry(session.id, "la-warotte", "La Warotte", VisitEntryKind.RIDE,
            "33333333-4444-5555-6666-000000000002")
        port.recordEntry(session.id, "le-restaurant", "Le Restaurant", VisitEntryKind.MEAL,
            "33333333-4444-5555-6666-000000000003")
        // Fresh holder over the same port: the whole journal comes back
        // by local read, types and counters included.
        val revived = VisitSessionStateHolder(port, VisitTarget.park("le-fleury"), this)
        revived.load()
        assertEquals(3, revived.state.value.entryCount)
        assertEquals(2, revived.state.value.rideCount)
        assertEquals(2, revived.state.value.ridesOf("la-warotte").size)
        revived.close()
    }

    @Test fun pauseResumeFinishFlowAndFailureKeepsSession() = runTest {
        val port = Port()
        val holder = VisitSessionStateHolder(port, VisitTarget.park("le-fleury"), this)
        holder.load()
        holder.start()
        holder.pause()
        assertEquals(VisitSessionState.PAUSED, holder.state.value.session?.state)
        holder.pause()
        assertEquals(VisitSessionState.PAUSED, holder.state.value.session?.state)
        holder.resume()
        assertEquals(VisitSessionState.ACTIVE, holder.state.value.session?.state)
        port.fail = true
        holder.pause()
        assertTrue(holder.state.value.failed)
        assertEquals(VisitSessionState.ACTIVE, holder.state.value.session?.state)
        port.fail = false
        holder.finish()
        assertNull(holder.state.value.session)
        assertEquals(VisitSessionState.FINISHED, port.session?.state)
        holder.close()
    }
}
