package apf.mobile.presentation.features.visit

import apf.mobile.domain.VisitSession

/** UI state of the local visit session panel (IMP-027). A non-null
 * [session] is always a state already persisted by the port; the panel
 * never announces a session the store has not committed. */
internal data class VisitSessionUiState(
    val session: VisitSession? = null,
    val loaded: Boolean = false,
    val busy: Boolean = false,
    val failed: Boolean = false,
)
