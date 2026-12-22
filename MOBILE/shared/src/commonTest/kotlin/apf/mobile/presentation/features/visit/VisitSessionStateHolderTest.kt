package apf.mobile.presentation.features.visit

import apf.mobile.application.CatalogResult
import apf.mobile.application.VisitSessions
import apf.mobile.domain.VisitRide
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
        val rideStore = mutableListOf<VisitRide>()
        private var rideSequence = 0
        override suspend fun recordRide(sessionId: String, itemId: String, itemName: String,
                                        gestureId: String): CatalogResult<VisitRide> {
            if (fail) return CatalogResult.InvalidResponse
            val current = session?.takeIf { it.id == sessionId } ?: return CatalogResult.InvalidResponse
            if (current.state != VisitSessionState.ACTIVE) return CatalogResult.InvalidResponse
            rideStore.firstOrNull { it.sessionId == sessionId && it.gestureId == gestureId }
                ?.let { return CatalogResult.Data(it) }
            val ride = VisitRide(
                "11111111-2222-3333-4444-" + (++rideSequence).toString().padStart(12, '0'),
                sessionId, itemId, itemName, Instant.parse("2026-12-19T10:00:00Z"), gestureId)
            rideStore += ride
            return CatalogResult.Data(ride)
        }
        override suspend fun undoRide(rideId: String): CatalogResult<VisitRide> {
            if (fail) return CatalogResult.InvalidResponse
            val ride = rideStore.firstOrNull { it.id == rideId } ?: return CatalogResult.InvalidResponse
            rideStore -= ride
            return CatalogResult.Data(ride)
        }
        override suspend fun rides(sessionId: String): CatalogResult<List<VisitRide>> {
            if (fail) return CatalogResult.InvalidResponse
            if (session?.id != sessionId) return CatalogResult.InvalidResponse
            return CatalogResult.Data(rideStore.filter { it.sessionId == sessionId })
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

    @Test fun recordRideAnnouncesOnlyAfterCommitAndUndoRemovesTheExactRide() = runTest {
        val port = Port()
        var gestures = 0
        val holder = VisitSessionStateHolder(port, VisitTarget.park("le-fleury"), this) {
            "33333333-4444-5555-6666-" + (++gestures).toString().padStart(12, '0')
        }
        holder.load()
        holder.start()
        holder.recordRide("la-warotte", "La Warotte")
        assertEquals(1, holder.state.value.rideCount)
        assertEquals(1, holder.state.value.ridesOf("la-warotte").size)
        // A second intentional tap is a second gesture: a second ride.
        holder.recordRide("la-warotte", "La Warotte")
        assertEquals(2, holder.state.value.rideCount)
        val firstRideId = holder.state.value.ridesOf("la-warotte").first().id
        // Undo removes the LATEST occurrence of the item, by exact ID.
        holder.undoLastRide("la-warotte")
        assertEquals(1, holder.state.value.rideCount)
        assertEquals(firstRideId, holder.state.value.ridesOf("la-warotte").single().id)
        assertEquals(1, port.rideStore.size)
        holder.close()
    }

    @Test fun recordRideFailureKeepsCountersAndPausedSessionRecordsNothing() = runTest {
        val port = Port()
        var gestures = 0
        val holder = VisitSessionStateHolder(port, VisitTarget.park("le-fleury"), this) {
            "33333333-4444-5555-6666-" + (++gestures).toString().padStart(12, '0')
        }
        holder.load()
        holder.start()
        holder.recordRide("la-warotte", "La Warotte")
        assertEquals(1, holder.state.value.rideCount)
        // Port failure: no optimistic increment, shown rides unchanged.
        port.fail = true
        holder.recordRide("la-warotte", "La Warotte")
        assertTrue(holder.state.value.failed)
        assertEquals(1, holder.state.value.rideCount)
        assertEquals(1, port.rideStore.size)
        port.fail = false
        // Paused session: the holder refuses before calling the port.
        holder.pause()
        holder.recordRide("la-warotte", "La Warotte")
        assertEquals(1, port.rideStore.size)
        assertEquals(1, holder.state.value.rideCount)
        holder.close()
    }

    @Test fun loadRecoversCommittedRidesAfterKill() = runTest {
        val port = Port()
        port.start(VisitTarget.park("le-fleury"))
        val session = assertNotNull(port.session)
        port.recordRide(session.id, "la-warotte", "La Warotte",
            "33333333-4444-5555-6666-000000000001")
        port.recordRide(session.id, "la-warotte", "La Warotte",
            "33333333-4444-5555-6666-000000000002")
        // Fresh holder over the same port: rides come back by local read.
        val revived = VisitSessionStateHolder(port, VisitTarget.park("le-fleury"), this)
        revived.load()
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
