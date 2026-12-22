package apf.mobile.application

import apf.mobile.domain.VisitRide
import apf.mobile.domain.VisitSession
import apf.mobile.domain.VisitTarget
import kotlin.time.Instant

/**
 * Local visit sessions port (IMP-027), supplied only by the pilot Dev
 * composition next to [OfflineDownloads]; production composition supplies
 * nothing, so no session can be created there. Local only: no account, no
 * network, no PASS contract, no GPS proof.
 *
 * Every mutating call persists durably BEFORE returning the new state
 * (persist before announce): a returned session is always recoverable by
 * [current] after a process kill, without any pack or network access.
 * [start] is idempotent for the currently open session: a double tap, a
 * retry or a crash between creation and announcement returns the existing
 * session instead of creating a second one (MOB-VIS-01). Starting a
 * different target while a session is open is refused, never implicit.
 */
interface VisitSessions {
    /** The single open (draft/active/paused) session, or null. Local read only. */
    suspend fun current(): CatalogResult<VisitSession?>

    /** Explicit user start for [target]; unsupported targets are refused
     * with [CatalogResult.InvalidResponse] and create nothing. */
    suspend fun start(target: VisitTarget): CatalogResult<VisitSession>
    suspend fun pause(sessionId: String): CatalogResult<VisitSession>
    suspend fun resume(sessionId: String): CatalogResult<VisitSession>
    suspend fun finish(sessionId: String): CatalogResult<VisitSession>

    /**
     * Records one ride occurrence on the ACTIVE session [sessionId]
     * (IMP-029). The occurrence is committed locally BEFORE it is returned:
     * no counter or announcement may precede this result. [gestureId]
     * identifies the intentional tap: replaying the same gesture returns
     * the already stored occurrence instead of counting a second ride,
     * while a new gesture is a new intentional ride. A session that is
     * absent or not ACTIVE, and any invalid identifier, are refused with
     * [CatalogResult.InvalidResponse] and write nothing.
     */
    suspend fun recordRide(sessionId: String, itemId: String, itemName: String,
                           gestureId: String): CatalogResult<VisitRide>

    /** Removes exactly the occurrence [rideId] (undo of one recorded
     * ride). An unknown ID is refused and removes nothing. */
    suspend fun undoRide(rideId: String): CatalogResult<VisitRide>

    /** All recorded occurrences of [sessionId], chronological. Local read
     * only; an unknown session is refused. */
    suspend fun rides(sessionId: String): CatalogResult<List<VisitRide>>
}

/** Injected clock for sessions: instant, local zone and its UTC offset.
 * Tests substitute a fake to prove day and time-zone changes. */
interface VisitClock {
    fun now(): Instant
    fun timeZoneId(): String
    fun utcOffsetMinutesAt(instant: Instant): Int
}

/** IMP-027 feature flag: local sessions exist only behind this flag, which
 * the pilot Dev composition checks before wiring the port. Turning it off
 * removes the entry point; stored drafts/sessions and their format are
 * preserved untouched (additive schema only, no server involved). Known
 * limit since IMP-029 raised the schema to v2: a rollback build that only
 * reads schema v1 refuses a v2 database instead of opening it; full
 * downgrade/integrity handling is IMP-032 territory. */
object VisitSessionFeature {
    const val ENABLED_FOR_PILOT_DEV: Boolean = true
}
