package apf.mobile.presentation.navigation

/** IMP-026 deep-link coordination state (MOB-APP-08).
 *
 * Immutable snapshot of everything the shell needs to render the deep
 * link flow: the dedicated no-disclosure notice and the pending link
 * whose park detail is still loading. The shell persists the four fields
 * with rememberSaveable, so an activity recreation (rotation, process
 * restore) restores the notice and the pending metadata, while the
 * consumed platform intent is never replayed (MainActivity drops it
 * after consumption). The original validated URL is retained verbatim so
 * the Web fallback keeps its slug: the public Web route is
 * `/{lang}/park/{id}/{slug}` and has no slugless variant.
 *
 * Transitions live in [ParkDeepLinkStateMachine], a pure object, so every
 * state change is unit-testable without Compose. */
internal data class ParkDeepLinkUiState(
    val noticeUrl: String? = null,
    val noticeVisible: Boolean = false,
    val pendingParkId: String? = null,
    val pendingRawUrl: String? = null,
)

internal object ParkDeepLinkStateMachine {
    /** Consumes one platform-delivered URL exactly once. The returned
     * result tells the shell which navigation side effects to perform
     * for an [ParkDeepLinkResult.OpenPark]. */
    fun consume(state: ParkDeepLinkUiState, rawUrl: String): Pair<ParkDeepLinkUiState, ParkDeepLinkResult> =
        when (val result = ParkDeepLink.parse(rawUrl)) {
            is ParkDeepLinkResult.OpenPark -> state.copy(
                noticeVisible = false,
                pendingParkId = result.parkId,
                pendingRawUrl = rawUrl,
            ) to result
            ParkDeepLinkResult.Unavailable -> state.copy(
                // The newest link wins: any park still loading for a
                // previous link is abandoned, so its late outcome can
                // never replace this link's notice or fallback.
                pendingParkId = null,
                pendingRawUrl = null,
                noticeUrl = rawUrl.takeIf { ParkDeepLink.isPublicHostUrl(it) },
                noticeVisible = true,
            ) to result
        }

    /** Leaving the linked park (back, or opening another park) abandons
     * the pending link: a later detail result is never attributed to it. */
    fun onNavigationParkChanged(state: ParkDeepLinkUiState, currentParkId: String): ParkDeepLinkUiState =
        if (state.pendingParkId != null && currentParkId != state.pendingParkId) {
            state.copy(pendingParkId = null, pendingRawUrl = null)
        } else {
            state
        }

    /** Applies a detail outcome to the pending link. A successful detail
     * for another park is not this link's outcome and changes nothing.
     * The returned flag is true when the failure fallback notice was
     * raised and the shell must clear the park selection. */
    fun onDetailResult(
        state: ParkDeepLinkUiState,
        isData: Boolean,
        loadedParkId: String?,
    ): Pair<ParkDeepLinkUiState, Boolean> {
        val pending = state.pendingParkId ?: return state to false
        if (isData && loadedParkId != pending) return state to false
        val cleared = state.copy(pendingParkId = null, pendingRawUrl = null)
        if (isData) return cleared to false
        return cleared.copy(noticeUrl = state.pendingRawUrl, noticeVisible = true) to true
    }

    /** The user leaves the dedicated state: dismiss button, bottom
     * navigation, or system back (handled by the shell before going back). */
    fun dismissNotice(state: ParkDeepLinkUiState): ParkDeepLinkUiState =
        state.copy(noticeVisible = false)
}
