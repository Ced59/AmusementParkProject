package apf.mobile.presentation.features.visit

/**
 * Which visit section the home screen shows (train 0.3 lot 3). The home
 * screen used to announce the visit through an unbuilt « coming next »
 * panel while the real entry point sat two destinations away, on the
 * local page of the installed park: the owner could no longer find
 * where a visit starts. The home visit slot now shows exactly one of
 * two real surfaces, derived here from the same states they read:
 *
 * - [DASHBOARD] — a visit concerns the home screen: an open session
 *   (draft included), a load failure, a just-finished recap awaiting
 *   dismissal, or the IMP-032 protected storage state. The field
 *   dashboard ([VisitDashboardPanel]) owns this case; it renders the
 *   first three itself and, for the protected state, deliberately
 *   renders nothing on Home — the explanation lives on the session
 *   surfaces, and no start may be offered here either.
 * - [START] — no visit exists and the verified park's copy is
 *   installed and usable: the entry panel names that park and offers
 *   the start action, which navigates to the park's local page — the
 *   one surface where a new session starts (IMP-027).
 * - [INSTALL] — no visit exists and no usable copy is installed (none
 *   at all, or one that can no longer be opened): the entry panel
 *   explains that a park must be installed first and leads to the
 *   explorer, whose park page carries the download.
 * - [NONE] — nothing may be announced yet: no visit port in this
 *   composition, or the session / pack reads have not completed. The
 *   home screen never guesses a state it has not read.
 *
 * The pilot composition supplies exactly one verified park (the
 * `OfflineDownloads` port is bound to it), so
 * « the installed park » is never an arbitrary choice; a future
 * multi-park port would feed this derivation from its installed list
 * instead of from the single pack state.
 */
internal enum class VisitHomeSection { DASHBOARD, START, INSTALL, NONE }

internal fun visitHomeSection(
    session: VisitSessionUiState?,
    dashboard: VisitDashboardUiState,
): VisitHomeSection {
    if (session == null) return VisitHomeSection.NONE
    if (session.session != null || session.failed || session.recap != null ||
        session.storageBlockReason != null
    ) return VisitHomeSection.DASHBOARD
    if (!session.loaded || !dashboard.packLoaded) return VisitHomeSection.NONE
    return when (dashboard.packState) {
        VisitPackState.READY -> VisitHomeSection.START
        VisitPackState.ABSENT, VisitPackState.UNAVAILABLE -> VisitHomeSection.INSTALL
        VisitPackState.UNKNOWN -> VisitHomeSection.NONE
    }
}
