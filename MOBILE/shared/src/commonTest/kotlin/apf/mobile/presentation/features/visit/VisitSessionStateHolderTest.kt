package apf.mobile.presentation.features.visit

import apf.mobile.application.CatalogResult
import apf.mobile.application.VisitClock
import apf.mobile.application.VisitCorrectionResult
import apf.mobile.application.VisitSessions
import apf.mobile.application.VisitStorageBlockReason
import apf.mobile.infrastructure.visit.BlockedVisitSessions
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
        /** The fake port's "now" for the future refusal: a correction
         * resolving later than this is [VisitCorrectionResult.InFuture],
         * any other refusal (including [fail]) is
         * [VisitCorrectionResult.Refused] — the two never mix. */
        var now: Instant = Instant.parse("2026-12-19T12:00:00Z")
        override suspend fun correctEntryTime(entryId: String, hour: Int,
                                              minute: Int): VisitCorrectionResult {
            if (fail) return VisitCorrectionResult.Refused
            if (hour !in 0..23 || minute !in 0..59) return VisitCorrectionResult.Refused
            val entry = entryStore.firstOrNull { it.id == entryId } ?: return VisitCorrectionResult.Refused
            val offset = localUtcOffsetMinutesAt(entry.occurredAtUtc)
            val correctedInstant = VisitLocalDate.atTimeOfDay(
                VisitLocalDate.of(entry.occurredAtUtc, offset), hour, minute, offset)
            if (correctedInstant > now) return VisitCorrectionResult.InFuture
            val corrected = entry.copy(occurredAtUtc = correctedInstant)
            entryStore[entryStore.indexOf(entry)] = corrected
            return VisitCorrectionResult.Corrected(corrected)
        }
        /** Fails ONLY the entries read (the post-correction reload, or
         * the load recovery), never the correction itself. */
        var failEntries = false
        override suspend fun entries(sessionId: String): CatalogResult<List<VisitJournalEntry>> {
            if (fail || failEntries) return CatalogResult.InvalidResponse
            if (session?.id != sessionId) return CatalogResult.InvalidResponse
            // The store reads (instant, insertion row): entryStore is in
            // insertion order and sortedBy is stable, so entries tied at
            // the same instant keep their insertion order, exactly like
            // the store, which fetches rows by rowid and sorts on the
            // parsed instant (never on the stored TEXT).
            return CatalogResult.Data(entryStore.filter { it.sessionId == sessionId }
                .sortedBy { it.occurredAtUtc })
        }
        override fun localUtcOffsetMinutesAt(instant: Instant): Int = 60
        override fun now(): Instant = now
        /** IMP-031: reopening returns the SAME finished session to
         * ACTIVE (the domain transition), never a new one. */
        override suspend fun reopen(sessionId: String): CatalogResult<VisitSession> {
            if (fail) return CatalogResult.InvalidResponse
            val current = session?.takeIf { it.id == sessionId } ?: return CatalogResult.InvalidResponse
            if (current.state != VisitSessionState.FINISHED) return CatalogResult.InvalidResponse
            val moved = current.transitionTo(VisitSessionState.ACTIVE, now)
                ?: return CatalogResult.InvalidResponse
            session = moved
            return CatalogResult.Data(moved)
        }
        /** Fails ONLY the carnet read (IMP-031 review): the session
         * recovery itself keeps succeeding. */
        var failCarnet = false
        override suspend fun finishedSessions(): CatalogResult<List<VisitSession>> {
            if (fail || failCarnet) return CatalogResult.InvalidResponse
            val finished = session?.takeIf { it.state == VisitSessionState.FINISHED }
            return CatalogResult.Data(listOfNotNull(finished))
        }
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
        // A failed correction (storage failure, a plain refusal) leaves
        // the shown journal untouched and raises ONLY the generic
        // failure: it must never be labelled as a future time (IMP-030
        // review, finding on the dedicated result).
        port.fail = true
        holder.correctEntryTime(meal.id, 12, 0)
        assertTrue(holder.state.value.failed)
        assertFalse(holder.state.value.correctionInFuture)
        assertEquals(Instant.parse("2026-12-19T08:30:00Z"),
            holder.state.value.entriesOf("le-restaurant").single().occurredAtUtc)
        port.fail = false
        // A correction the port refuses AS future (23:59 local is later
        // than the fake now, 12:00 UTC) raises the dedicated future flag;
        // the journal stays untouched.
        holder.correctEntryTime(meal.id, 23, 59)
        assertTrue(holder.state.value.failed)
        assertTrue(holder.state.value.correctionInFuture)
        assertEquals(Instant.parse("2026-12-19T08:30:00Z"),
            holder.state.value.entriesOf("le-restaurant").single().occurredAtUtc)
        // The next successful correction clears the flag.
        holder.correctEntryTime(meal.id, 9, 0)
        assertFalse(holder.state.value.correctionInFuture)
        assertFalse(holder.state.value.failed)
        holder.close()
    }

    @Test fun correctionReloadsTheStoredOrderSoUndoTargetsTheSameEntryAfterRestart() = runTest {
        val port = Port()
        var gestures = 0
        val holder = VisitSessionStateHolder(port, VisitTarget.park("le-fleury"), this) {
            "33333333-4444-5555-6666-" + (++gestures).toString().padStart(12, '0')
        }
        holder.load()
        holder.start()
        // Two rides of the same item, stored in this order: first at
        // 10:00 UTC, second at 11:00 UTC.
        port.entryInstant = Instant.parse("2026-12-19T10:00:00Z")
        holder.recordEntry("la-warotte", "La Warotte", VisitEntryKind.RIDE)
        port.entryInstant = Instant.parse("2026-12-19T11:00:00Z")
        holder.recordEntry("la-warotte", "La Warotte", VisitEntryKind.RIDE)
        val first = holder.state.value.entries[0]
        val second = holder.state.value.entries[1]
        // Move the second ride BEFORE the first (09:00 local = 08:00 UTC),
        // then correct the first one onto the exact same instant. The
        // stored order breaks the tie by insertion row — first, then
        // second — while a local re-sort of the shown list would have
        // kept the second first (IMP-030 review, tie ordering).
        holder.correctEntryTime(second.id, 9, 0)
        holder.correctEntryTime(first.id, 9, 0)
        val stored = (port.entries(assertNotNull(port.session).id) as CatalogResult.Data).value
        assertEquals(stored, holder.state.value.entries)
        assertEquals(listOf(first.id, second.id), holder.state.value.entries.map { it.id })
        // Undoing the latest ride of the item removes the SAME entry the
        // store considers last — the second one — exactly as after a
        // restart that re-reads the stored journal.
        holder.undoLastEntry("la-warotte")
        assertEquals(listOf(first.id), port.entryStore.map { it.id })
        assertEquals(listOf(first.id), holder.state.value.entries.map { it.id })
        holder.close()
    }

    @Test fun failedReloadAfterCorrectionStaysRetryableAndBlocksUndoUntilRecovered() = runTest {
        val port = Port()
        var gestures = 0
        val holder = VisitSessionStateHolder(port, VisitTarget.park("le-fleury"), this) {
            "33333333-4444-5555-6666-" + (++gestures).toString().padStart(12, '0')
        }
        holder.load()
        holder.start()
        port.entryInstant = Instant.parse("2026-12-19T10:00:00Z")
        holder.recordEntry("la-warotte", "La Warotte", VisitEntryKind.RIDE)
        port.entryInstant = Instant.parse("2026-12-19T11:00:00Z")
        holder.recordEntry("la-warotte", "La Warotte", VisitEntryKind.RIDE)
        val first = holder.state.value.entries[0]
        val second = holder.state.value.entries[1]
        // The second ride is corrected onto 08:00 UTC, but the reload of
        // the stored journal fails: the correction is committed in the
        // store, the shown order is the stale local one (IMP-030 review,
        // reload retry).
        port.failEntries = true
        holder.correctEntryTime(second.id, 9, 0)
        assertTrue(holder.state.value.failed)
        assertFalse(holder.state.value.correctionInFuture)
        // Not latched as loaded: the failure stays retryable by load().
        assertFalse(holder.state.value.loaded)
        assertEquals(2, port.entryStore.size)
        // While the shown order is stale, undo refuses to guess which
        // entry is last: nothing is removed.
        holder.undoLastEntry("la-warotte")
        assertEquals(2, port.entryStore.size)
        assertEquals(2, holder.state.value.entryCount)
        // The retry recovers the stored journal — the corrected ride
        // (08:00 UTC) now chronologically precedes the first one
        // (10:00 UTC) — and the state is loaded again.
        port.failEntries = false
        holder.load()
        assertTrue(holder.state.value.loaded)
        assertFalse(holder.state.value.failed)
        assertEquals(listOf(second.id, first.id), holder.state.value.entries.map { it.id })
        // Undo now targets the stored-last entry, the first one — the
        // entry the stale shown order would NOT have picked.
        holder.undoLastEntry("la-warotte")
        assertEquals(listOf(second.id), port.entryStore.map { it.id })
        assertEquals(listOf(second.id), holder.state.value.entries.map { it.id })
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

    @Test fun forgottenReminderOnlyForAnOpenVisitFromAnEarlierLocalDay() = runTest {
        // The fake clock reads 2026-12-19T12:00Z at +01:00: today is
        // 2026-12-19 local. A visit opened yesterday and never finished
        // raises the gentle reminder (IMP-031) — display only.
        val port = Port()
        fun sessionOf(state: VisitSessionState, localDate: String) = VisitSession(
            "11111111-2222-3333-4444-555555555555", VisitTarget.park("le-fleury"), state,
            localDate, "Europe/Paris",
            Instant.parse("2026-12-18T09:00:00Z"), Instant.parse("2026-12-18T09:00:00Z"),
            startedAtUtc = Instant.parse("2026-12-18T09:00:00Z"))
        port.session = sessionOf(VisitSessionState.ACTIVE, "2026-12-18")
        val holder = VisitSessionStateHolder(port, VisitTarget.park("le-fleury"), this)
        holder.load()
        assertTrue(holder.state.value.forgottenVisitReminder)
        // Nothing was finished or switched by the load: still ACTIVE.
        assertEquals(VisitSessionState.ACTIVE, holder.state.value.session?.state)
        holder.close()
        // A paused visit from yesterday reminds too.
        port.session = sessionOf(VisitSessionState.PAUSED, "2026-12-18")
        val paused = VisitSessionStateHolder(port, VisitTarget.park("le-fleury"), this)
        paused.load()
        assertTrue(paused.state.value.forgottenVisitReminder)
        paused.close()
        // A visit of today does not remind.
        port.session = sessionOf(VisitSessionState.ACTIVE, "2026-12-19")
        val today = VisitSessionStateHolder(port, VisitTarget.park("le-fleury"), this)
        today.load()
        assertFalse(today.state.value.forgottenVisitReminder)
        today.close()
        // A draft from yesterday does not remind: the visit never started.
        port.session = sessionOf(VisitSessionState.DRAFT, "2026-12-18")
            .copy(startedAtUtc = null)
        val draft = VisitSessionStateHolder(port, VisitTarget.park("le-fleury"), this)
        draft.load()
        assertFalse(draft.state.value.forgottenVisitReminder)
        draft.close()
    }

    @Test fun finishBuildsTheRecapAndMovesTheVisitToTheCarnet() = runTest {
        val port = Port()
        val holder = VisitSessionStateHolder(port, VisitTarget.park("le-fleury"), this)
        holder.load()
        holder.start()
        holder.recordEntry("la-warotte", "La Warotte", VisitEntryKind.RIDE)
        holder.recordEntry("la-warotte", "La Warotte", VisitEntryKind.RIDE)
        holder.recordEntry("le-bar", "Le Bar", VisitEntryKind.MEAL)
        holder.finish()
        // The open session clears and the recap is exact: 3 entries,
        // 2 rides, the meal never counted as a ride, 2 distinct items,
        // and the real start-to-finish span (09:00 -> 10:00 in the fake).
        assertNull(holder.state.value.session)
        val recap = assertNotNull(holder.state.value.recap)
        assertEquals(3, recap.totalEntries)
        assertEquals(2, recap.rideCount)
        assertEquals(1, recap.countsByKind[VisitEntryKind.MEAL])
        assertEquals(2, recap.distinctItems)
        assertEquals(60, recap.duration?.inWholeMinutes)
        assertEquals(3, recap.entries.size)
        // The finished visit is in the carnet at once.
        assertEquals(listOf(recap.session.id), holder.state.value.carnet.map { it.id })
        // Dismissing the recap keeps the carnet.
        holder.dismissRecap()
        assertNull(holder.state.value.recap)
        assertEquals(1, holder.state.value.carnet.size)
        holder.close()
    }

    @Test fun reopenFromTheCarnetRestoresTheSameSessionAndItsJournal() = runTest {
        val port = Port()
        val holder = VisitSessionStateHolder(port, VisitTarget.park("le-fleury"), this)
        holder.load()
        holder.start()
        holder.recordEntry("la-warotte", "La Warotte", VisitEntryKind.RIDE)
        val finishedId = assertNotNull(port.session).id
        holder.finish()
        assertEquals(1, holder.state.value.carnet.size)
        holder.reopen(finishedId)
        // Same session, ACTIVE again, journal back, carnet emptied of it.
        assertEquals(finishedId, holder.state.value.session?.id)
        assertEquals(VisitSessionState.ACTIVE, holder.state.value.session?.state)
        assertEquals(1, holder.state.value.entryCount)
        assertEquals(1, holder.state.value.rideCount)
        assertNull(holder.state.value.recap)
        assertTrue(holder.state.value.carnet.isEmpty())
        assertEquals(1, port.starts)
        holder.close()
    }

    @Test fun failedJournalReloadAfterReopenStaysRetryable() = runTest {
        // IMP-031 review: the reopen commits, but the journal reload
        // fails — the holder must not latch the empty journal as
        // loaded, or the entries stay lost and a later finish would
        // build its recap from that incomplete list.
        val port = Port()
        val holder = VisitSessionStateHolder(port, VisitTarget.park("le-fleury"), this)
        holder.load()
        holder.start()
        holder.recordEntry("la-warotte", "La Warotte", VisitEntryKind.RIDE)
        val finishedId = assertNotNull(port.session).id
        holder.finish()
        port.failEntries = true
        holder.reopen(finishedId)
        // The visit IS reopened (same session, ACTIVE), the journal
        // read failed, and the state is NOT latched as loaded.
        assertEquals(finishedId, holder.state.value.session?.id)
        assertEquals(VisitSessionState.ACTIVE, holder.state.value.session?.state)
        assertTrue(holder.state.value.failed)
        assertFalse(holder.state.value.loaded)
        assertEquals(0, holder.state.value.entryCount)
        // The next load() retries the read and recovers the journal.
        port.failEntries = false
        holder.load()
        assertTrue(holder.state.value.loaded)
        assertFalse(holder.state.value.failed)
        assertEquals(1, holder.state.value.entryCount)
        assertEquals(1, holder.state.value.rideCount)
        holder.close()
    }

    @Test fun reminderAppearsOnReentryAfterTheClockCrossesMidnight() = runTest {
        // IMP-031 review: the app process survives the night with the
        // visit still open. The first load reads today as the visit's
        // own day (no reminder); when the user comes back the next
        // day, a fresh load() — surface re-entry — re-reads the clock
        // and the reminder appears, without any reload of the session
        // and without closing anything.
        val port = Port()
        port.session = VisitSession(
            "11111111-2222-3333-4444-555555555555", VisitTarget.park("le-fleury"),
            VisitSessionState.ACTIVE, "2026-12-19", "Europe/Paris",
            Instant.parse("2026-12-19T09:00:00Z"), Instant.parse("2026-12-19T09:00:00Z"),
            startedAtUtc = Instant.parse("2026-12-19T09:00:00Z"))
        val holder = VisitSessionStateHolder(port, VisitTarget.park("le-fleury"), this)
        holder.load()
        assertEquals("2026-12-19", holder.state.value.todayLocalDate)
        assertFalse(holder.state.value.forgottenVisitReminder)
        // The clock crosses midnight; the process and holder survive.
        port.now = Instant.parse("2026-12-20T12:00:00Z")
        holder.load()
        assertEquals("2026-12-20", holder.state.value.todayLocalDate)
        assertTrue(holder.state.value.forgottenVisitReminder)
        assertEquals(VisitSessionState.ACTIVE, holder.state.value.session?.state)
        assertEquals(0, port.starts)
        holder.close()
    }

    @Test fun failedCarnetReadAtLoadIsRetriedOnTheNextLoad() = runTest {
        // IMP-031 review: the session recovery succeeds but the carnet
        // read fails transiently at load — the logbook must stay
        // retryable on the next load() instead of remaining invisible
        // until process restart.
        val port = Port()
        port.session = VisitSession(
            "11111111-2222-3333-4444-555555555555", VisitTarget.park("le-fleury"),
            VisitSessionState.FINISHED, "2026-12-18", "Europe/Paris",
            Instant.parse("2026-12-18T09:00:00Z"), Instant.parse("2026-12-18T18:00:00Z"),
            startedAtUtc = Instant.parse("2026-12-18T09:00:00Z"),
            finishedAtUtc = Instant.parse("2026-12-18T18:00:00Z"))
        port.failCarnet = true
        val holder = VisitSessionStateHolder(port, VisitTarget.park("le-fleury"), this)
        holder.load()
        assertTrue(holder.state.value.loaded)
        assertTrue(holder.state.value.failed)
        assertFalse(holder.state.value.carnetLoaded)
        assertTrue(holder.state.value.carnet.isEmpty())
        // Next surface entry: only the carnet read is retried, and the
        // finished visit becomes consultable.
        port.failCarnet = false
        holder.load()
        assertFalse(holder.state.value.failed)
        assertTrue(holder.state.value.carnetLoaded)
        assertEquals(listOf(port.session?.id), holder.state.value.carnet.map { it.id })
        holder.close()
    }

    @Test fun failedCarnetRefreshAfterFinishStaysRetryable() = runTest {
        // IMP-031 review (second round): the initial carnet read
        // succeeded, but the refresh after a successful finish fails —
        // the kept list is stale (it omits the just-finished visit),
        // so `carnetLoaded` must drop again and the next load() must
        // retry the read instead of trusting the stale carnet.
        val port = Port()
        val holder = VisitSessionStateHolder(port, VisitTarget.park("le-fleury"), this)
        holder.load()
        assertTrue(holder.state.value.carnetLoaded)
        holder.start()
        holder.recordEntry("la-warotte", "La Warotte", VisitEntryKind.RIDE)
        val finishedId = assertNotNull(port.session).id
        port.failCarnet = true
        holder.finish()
        // The finish committed and the recap is built, but the carnet
        // refresh failed: the carnet is not loaded, and the finished
        // visit is not in it yet.
        assertNotNull(holder.state.value.recap)
        assertTrue(holder.state.value.failed)
        assertFalse(holder.state.value.carnetLoaded)
        assertTrue(holder.state.value.carnet.isEmpty())
        // The next surface entry retries the carnet read alone and the
        // finished visit joins the logbook.
        port.failCarnet = false
        holder.load()
        assertFalse(holder.state.value.failed)
        assertTrue(holder.state.value.carnetLoaded)
        assertEquals(listOf(finishedId), holder.state.value.carnet.map { it.id })
        holder.close()
    }

    @Test fun finishIsNotCommittedWhileTheJournalCannotBeRead() = runTest {
        // IMP-031 review (third round): if the journal read fails, the
        // finish must not be committed and no recap may be presented —
        // a recap built from an incomplete list would state wrong
        // counts as a successful summary. The visit stays open and the
        // retry, once the read works again, finishes with an exact
        // recap re-read from the committed journal.
        val port = Port()
        val holder = VisitSessionStateHolder(port, VisitTarget.park("le-fleury"), this)
        holder.load()
        holder.start()
        holder.recordEntry("la-warotte", "La Warotte", VisitEntryKind.RIDE)
        holder.recordEntry("le-bar", "Le Bar", VisitEntryKind.MEAL)
        port.failEntries = true
        holder.finish()
        assertTrue(holder.state.value.failed)
        assertNull(holder.state.value.recap)
        assertEquals(VisitSessionState.ACTIVE, holder.state.value.session?.state)
        assertEquals(VisitSessionState.ACTIVE, port.session?.state)
        port.failEntries = false
        holder.finish()
        assertFalse(holder.state.value.failed)
        assertNull(holder.state.value.session)
        val recap = assertNotNull(holder.state.value.recap)
        assertEquals(2, recap.totalEntries)
        assertEquals(1, recap.rideCount)
        assertEquals(1, recap.countsByKind[VisitEntryKind.MEAL])
        holder.close()
    }

    @Test fun failedJournalReadAtRecoveryStaysRetryable() = runTest {
        // IMP-031 review (third round): the session read succeeds at
        // load but the journal read fails — the recovery is not
        // complete, so `loaded` must not latch on an empty journal.
        val port = Port()
        port.start(VisitTarget.park("le-fleury"))
        val session = assertNotNull(port.session)
        port.recordEntry(session.id, "la-warotte", "La Warotte", VisitEntryKind.RIDE,
            "33333333-4444-5555-6666-000000000001")
        port.failEntries = true
        val holder = VisitSessionStateHolder(port, VisitTarget.park("le-fleury"), this)
        holder.load()
        assertTrue(holder.state.value.failed)
        assertFalse(holder.state.value.loaded)
        assertEquals(0, holder.state.value.entryCount)
        port.failEntries = false
        holder.load()
        assertTrue(holder.state.value.loaded)
        assertFalse(holder.state.value.failed)
        assertEquals(1, holder.state.value.entryCount)
        assertEquals(1, holder.state.value.rideCount)
        holder.close()
    }

    @Test fun carnetConsultationReadsTheJournalWithoutReopening() = runTest {
        val port = Port()
        val holder = VisitSessionStateHolder(port, VisitTarget.park("le-fleury"), this)
        holder.load()
        holder.start()
        holder.recordEntry("la-warotte", "La Warotte", VisitEntryKind.RIDE)
        holder.recordEntry("le-bar", "Le Bar", VisitEntryKind.MEAL)
        val finishedId = assertNotNull(port.session).id
        holder.finish()
        holder.openCarnet(finishedId)
        // The finished journal is consultable, in order, and the visit
        // stays finished: consultation is a read, never a reopening.
        assertEquals(finishedId, holder.state.value.carnetSession?.id)
        assertEquals(2, holder.state.value.carnetEntries.size)
        assertEquals(VisitEntryKind.RIDE, holder.state.value.carnetEntries[0].kind)
        assertNull(holder.state.value.session)
        assertEquals(VisitSessionState.FINISHED, port.session?.state)
        holder.closeCarnet()
        assertNull(holder.state.value.carnetSession)
        assertTrue(holder.state.value.carnetEntries.isEmpty())
        holder.close()
    }

    /** IMP-032: a blocked port (session database not openable safely,
     * data preserved untouched) surfaces its reason as a terminal
     * explained state — no session, no transient-failure flag, nothing
     * retryable against a store that is not there. */
    @Test fun blockedStorageSurfacesTheReasonAndNoSession() = runTest {
        val clock = object : VisitClock {
            override fun now(): Instant = Instant.parse("2026-12-19T09:00:00Z")
            override fun timeZoneId(): String = "Europe/Paris"
            override fun utcOffsetMinutesAt(instant: Instant): Int = 60
        }
        val holder = VisitSessionStateHolder(
            BlockedVisitSessions(clock, VisitStorageBlockReason.DAMAGED),
            VisitTarget.park("le-fleury"), this)
        holder.load()
        assertEquals(VisitStorageBlockReason.DAMAGED, holder.state.value.storageBlockReason)
        assertNull(holder.state.value.session)
        assertFalse(holder.state.value.failed)
        holder.close()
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
