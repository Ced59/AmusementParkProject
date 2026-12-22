package apf.mobile.presentation.features.visit

import apf.mobile.domain.VisitRide
import apf.mobile.domain.VisitSession

/** UI state of the local visit session panel (IMP-027). A non-null
 * [session] is always a state already persisted by the port; the panel
 * never announces a session the store has not committed. The same rule
 * covers [rides] (IMP-029): an occurrence appears here only after the
 * port returned it, so every counter derived from this list is a count of
 * committed writes, never an optimistic increment. */
internal data class VisitSessionUiState(
    val session: VisitSession? = null,
    val rides: List<VisitRide> = emptyList(),
    val loaded: Boolean = false,
    val busy: Boolean = false,
    val failed: Boolean = false,
) {
    /** Total recorded rides of the shown session (committed only). */
    val rideCount: Int get() = rides.size

    /** Recorded rides of one catalogue item, chronological. */
    fun ridesOf(itemId: String): List<VisitRide> = rides.filter { it.itemId == itemId }
}
