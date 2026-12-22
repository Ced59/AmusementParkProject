package apf.mobile.infrastructure.visit

import apf.mobile.application.CatalogResult
import apf.mobile.application.VisitClock
import apf.mobile.application.VisitSessions
import apf.mobile.domain.VisitLocalDate
import apf.mobile.domain.VisitRide
import apf.mobile.domain.VisitSession
import apf.mobile.domain.VisitSessionState
import apf.mobile.domain.VisitTarget
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * [VisitSessions] over the dedicated session database (IMP-027).
 * [supportedParkId] is the exact park of the verified pilot pack: a session
 * may only target that park; any other kind/ID is an explicit refusal, not
 * a creation. All operations are serialized, and each mutation is committed
 * by the store before its result is returned (persist before announce).
 *
 * The store is synchronous SQLite, so every operation runs inside
 * [withContext] on [storageDispatcher] (background [Dispatchers.IO] by
 * default, the pattern of `DurablePilotPackStore`): presentation callers
 * launch from the UI scope — the visit state holder even launches
 * UNDISPATCHED — and must never run a query or a durable transaction on
 * the UI thread. The [Mutex] is acquired inside that context, so
 * serialization and commit-before-return are unchanged; the dispatcher is
 * injectable only so tests can prove the hop.
 */
internal class SqliteVisitSessions(
    private val store: SqliteVisitSessionStore,
    private val clock: VisitClock,
    private val newSessionId: () -> String,
    private val supportedParkId: String,
    private val storageDispatcher: CoroutineDispatcher = Dispatchers.IO,
) : VisitSessions {
    private val operations = Mutex()

    fun close() = store.close()

    override suspend fun current(): CatalogResult<VisitSession?> = guarded {
        CatalogResult.Data(store.current())
    }

    override suspend fun start(target: VisitTarget): CatalogResult<VisitSession> = guarded {
        if (target.kind != VisitTarget.KIND_PARK || target.id != supportedParkId) {
            return@guarded CatalogResult.InvalidResponse
        }
        target.validate()
        val existing = store.current()
        if (existing != null) {
            // Double tap / retry / crash after creation: never a second
            // session. A draft is activated explicitly by this same tap;
            // an open session for another target is a refusal.
            if (existing.target != target) return@guarded CatalogResult.InvalidResponse
            if (existing.state != VisitSessionState.DRAFT) return@guarded CatalogResult.Data(existing)
            return@guarded transition(existing, VisitSessionState.ACTIVE)
        }
        val now = clock.now()
        val draft = VisitSession(
            id = newSessionId(),
            target = target,
            state = VisitSessionState.DRAFT,
            localDate = VisitLocalDate.of(now, clock.utcOffsetMinutesAt(now)),
            timeZoneId = clock.timeZoneId(),
            createdAtUtc = now,
            updatedAtUtc = now,
        )
        // Persist the draft first, then the activation: a crash between the
        // two commits leaves a recoverable draft, never a phantom active
        // session, and nothing is announced before either commit.
        val persisted = store.insert(draft)
        if (persisted != draft) {
            // A racing writer won; apply the same rules to its session.
            if (persisted.target != target) return@guarded CatalogResult.InvalidResponse
            if (persisted.state != VisitSessionState.DRAFT) return@guarded CatalogResult.Data(persisted)
            return@guarded transition(persisted, VisitSessionState.ACTIVE)
        }
        transition(persisted, VisitSessionState.ACTIVE)
    }

    override suspend fun pause(sessionId: String): CatalogResult<VisitSession> =
        mutate(sessionId, VisitSessionState.PAUSED)

    override suspend fun resume(sessionId: String): CatalogResult<VisitSession> =
        mutate(sessionId, VisitSessionState.ACTIVE)

    override suspend fun finish(sessionId: String): CatalogResult<VisitSession> =
        mutate(sessionId, VisitSessionState.FINISHED)

    override suspend fun recordRide(sessionId: String, itemId: String, itemName: String,
                                    gestureId: String): CatalogResult<VisitRide> = guarded {
        // Only an ACTIVE session records rides: draft, paused and finished
        // sessions are explicit refusals that write nothing (IMP-029).
        val session = store.byId(sessionId) ?: return@guarded CatalogResult.InvalidResponse
        if (session.state != VisitSessionState.ACTIVE) return@guarded CatalogResult.InvalidResponse
        // A replayed gesture returns the stored occurrence, never a second
        // ride; this read is inside the same serialized section as the
        // insert below, and the store re-checks inside its transaction.
        store.rideByGesture(sessionId, gestureId)?.let { return@guarded CatalogResult.Data(it) }
        val ride = VisitRide(
            id = newSessionId(),
            sessionId = sessionId,
            itemId = itemId,
            itemName = itemName,
            occurredAtUtc = clock.now(),
            gestureId = gestureId,
        )
        ride.validate()
        // Committed by the store before this result exists: no counter or
        // announcement can precede the durable write.
        CatalogResult.Data(store.insertRide(ride))
    }

    override suspend fun undoRide(rideId: String): CatalogResult<VisitRide> = guarded {
        CatalogResult.Data(store.deleteRide(rideId))
    }

    override suspend fun rides(sessionId: String): CatalogResult<List<VisitRide>> = guarded {
        store.byId(sessionId) ?: return@guarded CatalogResult.InvalidResponse
        CatalogResult.Data(store.rides(sessionId))
    }

    private suspend fun mutate(sessionId: String, next: VisitSessionState): CatalogResult<VisitSession> = guarded {
        val stored = store.byId(sessionId) ?: return@guarded CatalogResult.InvalidResponse
        transition(stored, next)
    }

    private fun transition(stored: VisitSession, next: VisitSessionState): CatalogResult<VisitSession> {
        val moved = stored.transitionTo(next, clock.now()) ?: return CatalogResult.InvalidResponse
        return CatalogResult.Data(store.update(stored, moved))
    }

    private suspend fun <T> guarded(block: suspend () -> CatalogResult<T>): CatalogResult<T> =
        withContext(storageDispatcher) {
            operations.withLock {
                try {
                    block()
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (_: Exception) {
                    CatalogResult.InvalidResponse
                }
            }
        }
}
