package apf.mobile.application

import apf.mobile.domain.VisitEntryKind
import apf.mobile.domain.VisitJournalEntry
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
    /**
     * Why the durable visit storage is blocked, or null when it opened
     * normally (IMP-032, MOB-VIS-08). A blocked port is supplied INSTEAD
     * of the SQLite port when the session database cannot be opened
     * safely — written by a newer build, or damaged: every read and
     * mutation then refuses, the stored data is left strictly untouched
     * (never an automatic reset), and presentation explains the state
     * and its recovery path instead of the visit surface silently
     * vanishing or the whole composition crashing at startup.
     */
    fun storageBlockReason(): VisitStorageBlockReason? = null

    /** The single open (draft/active/paused) session, or null. Local read only. */
    suspend fun current(): CatalogResult<VisitSession?>

    /** Explicit user start for [target]; unsupported targets are refused
     * with [CatalogResult.InvalidResponse] and create nothing. */
    suspend fun start(target: VisitTarget): CatalogResult<VisitSession>
    suspend fun pause(sessionId: String): CatalogResult<VisitSession>
    suspend fun resume(sessionId: String): CatalogResult<VisitSession>
    suspend fun finish(sessionId: String): CatalogResult<VisitSession>

    /**
     * Explicitly reopens the FINISHED session [sessionId] (IMP-031): the
     * SAME session returns to ACTIVE — same ID, same journal, original
     * start stamp kept, finish stamp cleared until its next explicit
     * finish. Reopening never creates a new session. It is refused,
     * writing nothing, when the session is unknown or not finished, and
     * while another session is open (the single-open-session rule also
     * binds reopening). Nothing ever reopens a session automatically.
     */
    suspend fun reopen(sessionId: String): CatalogResult<VisitSession>

    /** The finished sessions of the local carnet (IMP-031, MOB-PASS-01),
     * most recently finished first. Local read only; their journals are
     * read back with [entries] and are closed to correction — reopening
     * with [reopen] is the only way back to an editable journal. */
    suspend fun finishedSessions(): CatalogResult<List<VisitSession>>

    /** The injected clock's current instant, as a pure read: presentation
     * derives the local day from it (with [localUtcOffsetMinutesAt]) for
     * the forgotten-visit reminder, so the reminder and the stored
     * session snapshot always share one clock. */
    fun now(): Instant

    /**
     * Records one journal entry of the explicit [kind] on the ACTIVE
     * session [sessionId] (IMP-029 rides, generalized by IMP-030). The
     * entry is committed locally BEFORE it is returned: no counter or
     * announcement may precede this result. [gestureId] identifies the
     * intentional tap: replaying the same gesture returns the already
     * stored entry instead of counting a second one, while a new gesture
     * is a new intentional entry. A session that is absent or not ACTIVE,
     * and any invalid identifier, are refused with
     * [CatalogResult.InvalidResponse] and write nothing. The [kind] is
     * stored with the entry: a meal, a show, a shop visit or a service
     * NEVER becomes a ride and never feeds the ride counter (MOB-VIS-04).
     */
    suspend fun recordEntry(sessionId: String, itemId: String, itemName: String,
                            kind: VisitEntryKind, gestureId: String): CatalogResult<VisitJournalEntry>

    /** Removes exactly the entry [entryId] (undo of one recorded entry,
     * or deletion of an erroneous journal entry, MOB-VIS-05). An unknown
     * ID is refused and removes nothing. */
    suspend fun removeEntry(entryId: String): CatalogResult<VisitJournalEntry>

    /**
     * Corrects the time of the entry [entryId] to [hour]:[minute] LOCAL
     * wall time of its own local day (MOB-VIS-05), converted with the
     * session zone offset in force at the CORRECTED instant (resolved by
     * iteration, so a correction crossing a daylight-saving change still
     * stores the wall time that was entered). A wall time that does not
     * exist on that day (inside the spring-forward gap) is refused: no
     * instant displays as that time, and committing another instant
     * would silently store a different time than the one entered. The corrected entry is
     * committed before it is returned, so after a restart the timeline
     * order and the counters agree with the stored journal. The result is
     * the dedicated [VisitCorrectionResult], NOT a [CatalogResult]: a
     * refusal because the corrected instant is in the future (later than
     * the injected clock's now — a correction states when an entry DID
     * happen; exactly now is accepted) is distinguishable from every
     * other refusal (unknown entry, invalid time, entry of a FINISHED
     * session — the closed journal belongs to the IMP-031 carnet — or a
     * storage failure), so presentation never labels a technical failure
     * as a future time. Every refusal writes nothing.
     */
    suspend fun correctEntryTime(entryId: String, hour: Int, minute: Int): VisitCorrectionResult

    /** All journal entries of [sessionId], chronological. Local read
     * only; an unknown session is refused. */
    suspend fun entries(sessionId: String): CatalogResult<List<VisitJournalEntry>>

    /** UTC offset (minutes) in force in the session zone at [instant],
     * from the same injected clock that stamps the entries: presentation
     * derives local wall time from it with the pure domain conversion, so
     * display and correction always use one offset source. Pure read. */
    fun localUtcOffsetMinutesAt(instant: Instant): Int
}

/**
 * Dedicated result of [VisitSessions.correctEntryTime] (IMP-030 review):
 * the future refusal is a distinct outcome, not one refusal among others,
 * so the journal panel shows its dedicated « time in the future » message
 * ONLY for that real refusal and the generic failure message otherwise.
 */
sealed interface VisitCorrectionResult {
    /** The corrected entry, committed before this result exists. */
    data class Corrected(val entry: VisitJournalEntry) : VisitCorrectionResult

    /** The entered wall time resolves to an instant later than now:
     * refused, nothing written. */
    data object InFuture : VisitCorrectionResult

    /** Any other refusal (unknown entry, invalid time, FINISHED session)
     * or a storage failure: refused, nothing written. */
    data object Refused : VisitCorrectionResult
}

/** Why a [VisitSessions] port is blocked at open (IMP-032): the durable
 * database was left strictly untouched in both cases and no mutation is
 * possible until the block clears. */
enum class VisitStorageBlockReason {
    /** The database schema is NEWER than this build knows: it was
     * written by a newer version of the app. Recovery: update the app —
     * the newer build reads the data exactly as it was left. */
    NEWER_SCHEMA,

    /** The database failed its open-time verification (foreign file,
     * failed integrity check, unreadable schema): opening it could
     * destroy data, so nothing is read or written. Recovery: the file
     * stays preserved on the device for a future build or support. */
    DAMAGED,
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
 * preserved untouched (additive schema only, no server involved). Since
 * IMP-032, a build meeting a database it cannot open safely (newer
 * schema, failed integrity check) does not crash or reset anything: the
 * composition supplies a blocked port that refuses every operation and
 * explains the state (see [VisitSessions.storageBlockReason]). */
object VisitSessionFeature {
    const val ENABLED_FOR_PILOT_DEV: Boolean = true
}
