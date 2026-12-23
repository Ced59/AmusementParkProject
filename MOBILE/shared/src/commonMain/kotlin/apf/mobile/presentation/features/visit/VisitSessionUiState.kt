package apf.mobile.presentation.features.visit

import apf.mobile.domain.VisitEntryKind
import apf.mobile.domain.VisitJournalEntry
import apf.mobile.domain.VisitSession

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
) {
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
