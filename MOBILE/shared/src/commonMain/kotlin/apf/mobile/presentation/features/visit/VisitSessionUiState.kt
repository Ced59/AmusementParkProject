package apf.mobile.presentation.features.visit

import apf.mobile.application.VisitStorageBlockReason
import apf.mobile.domain.VisitEntryKind
import apf.mobile.domain.VisitJournalEntry
import apf.mobile.domain.VisitRecap
import apf.mobile.domain.VisitSession
import apf.mobile.domain.VisitSessionState

/** UI state of the local visit session panel (IMP-027). A non-null
 * [session] is always a state already persisted by the port; the panel
 * never announces a session the store has not committed. The same rule
 * covers [entries] (IMP-029/030): an entry appears here only after the
 * port returned it, so every counter derived from this list is a count of
 * committed writes, never an optimistic increment. */
internal data class VisitSessionUiState(
    val session: VisitSession? = null,
    val entries: List<VisitJournalEntry> = emptyList(),
    val loaded: Boolean = false,
    val busy: Boolean = false,
    val failed: Boolean = false,
    /** The last time correction was refused because the requested time
     * is in the future: the journal panel shows the dedicated message
     * instead of the generic failure. Cleared by the next journal action. */
    val correctionInFuture: Boolean = false,
    /** End-of-visit recap of the session the user has just finished
     * (IMP-031): built by the holder from the committed session and
     * journal the moment the finish commits, so it is shown exactly
     * once, from stored data only. Null while no finish just happened. */
    val recap: VisitRecap? = null,
    /** Finished sessions of the local carnet (IMP-031, MOB-PASS-01),
     * most recently finished first, as last read from the port. */
    val carnet: List<VisitSession> = emptyList(),
    /** Whether the carnet read has succeeded at least once on this
     * holder (IMP-031 review): tracked separately from [loaded] so a
     * transient carnet failure at load stays retryable on the next
     * surface entry instead of hiding the logbook until process
     * restart, while the recovered session itself is never re-read. */
    val carnetLoaded: Boolean = false,
    /** The finished session whose journal is being consulted in the
     * carnet, with its entries in [carnetEntries]: read-only — a
     * finished journal is never corrected in place (IMP-030 rule kept);
     * reopening the session is the only way back to editing. */
    val carnetSession: VisitSession? = null,
    val carnetEntries: List<VisitJournalEntry> = emptyList(),
    /** Local date of today, read from the port's injected clock at the
     * last load or action (IMP-031): the forgotten-visit reminder is
     * derived from it, never from a second clock. */
    val todayLocalDate: String? = null,
    /** Why the durable visit storage is blocked (IMP-032, MOB-VIS-08),
     * read from the port at load: the database could not be opened
     * safely and was left strictly untouched. While non-null the panel
     * shows ONLY the protected-state explanation and its recovery path —
     * no session action is offered, because every one would refuse. */
    val storageBlockReason: VisitStorageBlockReason? = null,
) {
    /** Forgotten-visit reminder (owner decision, 2026-12-23): an open
     * session (active or paused) whose local start day is BEFORE today
     * is still open — the user is gently invited to resume or finish
     * it. Nothing is ever closed, finished or switched automatically:
     * the reminder is a display derivation only (MOB-VIS-06). A draft
     * never triggers it (the visit has not started) and neither does a
     * session of today. ISO local dates compare chronologically as
     * plain strings. */
    val forgottenVisitReminder: Boolean
        get() = session != null &&
            (session.state == VisitSessionState.ACTIVE || session.state == VisitSessionState.PAUSED) &&
            todayLocalDate != null && session.localDate < todayLocalDate

    /** Total journal entries of the shown session (committed only). */
    val entryCount: Int get() = entries.size

    /** Recorded rides of the shown session (committed only). Only
     * entries of kind [VisitEntryKind.RIDE] count (IMP-030, MOB-VIS-04):
     * a meal, a show, a shop visit or a service never inflates this
     * counter. */
    val rideCount: Int get() = entries.count { it.kind == VisitEntryKind.RIDE }

    /** Journal entries of one catalogue item, chronological. */
    fun entriesOf(itemId: String): List<VisitJournalEntry> = entries.filter { it.itemId == itemId }

    /** Recorded rides of one catalogue item, chronological. */
    fun ridesOf(itemId: String): List<VisitJournalEntry> =
        entries.filter { it.itemId == itemId && it.kind == VisitEntryKind.RIDE }
}
