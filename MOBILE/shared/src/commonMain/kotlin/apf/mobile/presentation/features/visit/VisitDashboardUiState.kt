package apf.mobile.presentation.features.visit

/**
 * Pack availability shown next to the open session on the field dashboard
 * (IMP-028, UX-VIS-09). Read once from the locally installed copy: [READY]
 * is a usable copy, [ABSENT] means no copy at all on this device and
 * [UNAVAILABLE] a copy that can no longer be opened (expired, withdrawn,
 * clock refusal, cleanup pending). The session itself never depends on
 * any of these states: it lives in its own database and stays fully
 * usable offline and without a pack (IMP-027). No network state is shown:
 * no connectivity port exists in the application layer and no dashboard
 * action needs one — every action here is local by construction.
 */
internal enum class VisitPackState { UNKNOWN, READY, ABSENT, UNAVAILABLE }

internal data class VisitDashboardUiState(
    val packState: VisitPackState = VisitPackState.UNKNOWN,
    val packExpiresAtUtc: String? = null,
    val packLoaded: Boolean = false,
)
