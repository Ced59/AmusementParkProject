package apf.mobile.infrastructure.visit

import apf.mobile.application.CatalogResult
import apf.mobile.application.VisitClock
import apf.mobile.application.VisitCorrectionResult
import apf.mobile.application.VisitSessions
import apf.mobile.domain.VisitEntryKind
import apf.mobile.domain.VisitJournalEntry
import apf.mobile.domain.VisitLocalDate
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
import kotlin.time.Instant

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

    override suspend fun reopen(sessionId: String): CatalogResult<VisitSession> = guarded {
        val stored = store.byId(sessionId) ?: return@guarded CatalogResult.InvalidResponse
        if (stored.state != VisitSessionState.FINISHED) return@guarded CatalogResult.InvalidResponse
        // The single-open-session rule binds reopening too: while another
        // session is open, reopening is an explicit refusal, never an
        // implicit replacement (the store's partial unique index is the
        // second line of defence).
        if (store.current() != null) return@guarded CatalogResult.InvalidResponse
        transition(stored, VisitSessionState.ACTIVE)
    }

    override suspend fun finishedSessions(): CatalogResult<List<VisitSession>> = guarded {
        CatalogResult.Data(store.finished())
    }

    override fun now(): Instant = clock.now()

    override suspend fun recordEntry(sessionId: String, itemId: String, itemName: String,
                                     kind: VisitEntryKind,
                                     gestureId: String): CatalogResult<VisitJournalEntry> = guarded {
        // Only an ACTIVE session records entries: draft, paused and
        // finished sessions are explicit refusals that write nothing
        // (IMP-029, kept by IMP-030 for every kind).
        val session = store.byId(sessionId) ?: return@guarded CatalogResult.InvalidResponse
        if (session.state != VisitSessionState.ACTIVE) return@guarded CatalogResult.InvalidResponse
        // A replayed gesture returns the stored entry, never a second
        // one; this read is inside the same serialized section as the
        // insert below, and the store re-checks inside its transaction.
        store.entryByGesture(sessionId, gestureId)?.let { return@guarded CatalogResult.Data(it) }
        val entry = VisitJournalEntry(
            id = newSessionId(),
            sessionId = sessionId,
            itemId = itemId,
            itemName = itemName,
            kind = kind,
            occurredAtUtc = clock.now(),
            gestureId = gestureId,
        )
        entry.validate()
        // Committed by the store before this result exists: no counter or
        // announcement can precede the durable write.
        CatalogResult.Data(store.insertEntry(entry))
    }

    override suspend fun removeEntry(entryId: String): CatalogResult<VisitJournalEntry> = guarded {
        CatalogResult.Data(store.deleteEntry(entryId))
    }

    override suspend fun correctEntryTime(entryId: String, hour: Int,
                                          minute: Int): VisitCorrectionResult = guardedCorrection {
        if (hour !in 0..23 || minute !in 0..59) return@guardedCorrection VisitCorrectionResult.Refused
        val entry = store.entryById(entryId) ?: return@guardedCorrection VisitCorrectionResult.Refused
        // The journal of a FINISHED session is closed (its consultation
        // and any reopening belong to IMP-031): no silent rewrite.
        val session = store.byId(entry.sessionId) ?: return@guardedCorrection VisitCorrectionResult.Refused
        if (session.state == VisitSessionState.FINISHED) return@guardedCorrection VisitCorrectionResult.Refused
        // Local wall time of the entry's own local day. The offset must be
        // the one in force at the CORRECTED instant, not at the entry
        // instant: reusing the origin offset across a daylight-saving
        // change would store a different wall time than the one entered.
        // The offset at the target is resolved by fixed-point iteration —
        // guess the instant with the current offset, read the offset in
        // force there, recompute — which settles within two steps for a
        // real zone clock; the bound only guards a pathological clock.
        val localDate = VisitLocalDate.of(entry.occurredAtUtc,
            clock.utcOffsetMinutesAt(entry.occurredAtUtc))
        var offset = clock.utcOffsetMinutesAt(entry.occurredAtUtc)
        var correctedInstant = VisitLocalDate.atTimeOfDay(localDate, hour, minute, offset)
        repeat(3) {
            val targetOffset = clock.utcOffsetMinutesAt(correctedInstant)
            if (targetOffset != offset) {
                offset = targetOffset
                correctedInstant = VisitLocalDate.atTimeOfDay(localDate, hour, minute, offset)
            }
        }
        // Round-trip guard: the committed instant must read back as
        // exactly the entered wall time on the entry's local day. A wall
        // time inside the spring-forward gap does not exist: the
        // iteration oscillates between the two offsets and any result
        // would display a DIFFERENT time than the one entered, so the
        // correction is refused and nothing is written. (An ambiguous
        // fall-back time passes: it exists, and the iteration settles on
        // one of its two occurrences.)
        val settledOffset = clock.utcOffsetMinutesAt(correctedInstant)
        val enteredWallTime = hour.toString().padStart(2, '0') + ":" +
            minute.toString().padStart(2, '0')
        if (VisitLocalDate.of(correctedInstant, settledOffset) != localDate ||
            VisitLocalDate.timeOfDay(correctedInstant, settledOffset) != enteredWallTime) {
            return@guardedCorrection VisitCorrectionResult.Refused
        }
        // A correction states when an entry DID happen: an instant later
        // than the injected clock's now is a future time and is refused
        // without any write, as its OWN outcome (owner decision,
        // 2026-12-23). Exactly now is accepted.
        if (correctedInstant > clock.now()) return@guardedCorrection VisitCorrectionResult.InFuture
        val corrected = entry.copy(occurredAtUtc = correctedInstant)
        VisitCorrectionResult.Corrected(store.updateEntryTime(entry, corrected))
    }

    override suspend fun entries(sessionId: String): CatalogResult<List<VisitJournalEntry>> = guarded {
        store.byId(sessionId) ?: return@guarded CatalogResult.InvalidResponse
        CatalogResult.Data(store.entries(sessionId))
    }

    override fun localUtcOffsetMinutesAt(instant: Instant): Int = clock.utcOffsetMinutesAt(instant)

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

    /** Same serialization and storage hop as [guarded], for the dedicated
     * correction result: a storage failure is a plain
     * [VisitCorrectionResult.Refused], never an [VisitCorrectionResult.InFuture]. */
    private suspend fun guardedCorrection(block: suspend () -> VisitCorrectionResult): VisitCorrectionResult =
        withContext(storageDispatcher) {
            operations.withLock {
                try {
                    block()
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (_: Exception) {
                    VisitCorrectionResult.Refused
                }
            }
        }
}
