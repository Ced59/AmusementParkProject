package apf.mobile.presentation.navigation

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.setValue

/** IMP-026 deep-link coordination state (MOB-APP-08).
 *
 * Owns the dedicated no-disclosure notice and the pending link whose park
 * detail is still loading, independently from the shell composable so the
 * transitions are unit-testable. The state is saveable: an activity
 * recreation (rotation, process restore) restores the notice and the
 * pending metadata, while the consumed platform intent is never replayed
 * (MainActivity drops it after consumption). The original validated URL
 * is retained verbatim so the Web fallback keeps its slug: the public Web
 * route is `/{lang}/park/{id}/{slug}` and has no slugless variant. */
internal class ParkDeepLinkCoordinator(
    noticeUrl: String? = null,
    noticeVisible: Boolean = false,
    pendingParkId: String? = null,
    pendingRawUrl: String? = null,
) {
    /** Web fallback offered with the notice: the original link, only when
     * it targets the exact public host; otherwise null (no fallback). */
    var noticeUrl by mutableStateOf(noticeUrl)
        private set
    var noticeVisible by mutableStateOf(noticeVisible)
        private set
    /** Park whose detail load decides this link's outcome, or null. */
    var pendingParkId by mutableStateOf(pendingParkId)
        private set
    var pendingRawUrl by mutableStateOf(pendingRawUrl)
        private set

    /** Consumes one platform-delivered URL exactly once and returns the
     * parse result so the shell can perform the navigation side effects
     * of an [ParkDeepLinkResult.OpenPark]. */
    fun consume(rawUrl: String): ParkDeepLinkResult =
        when (val result = ParkDeepLink.parse(rawUrl)) {
            is ParkDeepLinkResult.OpenPark -> {
                noticeVisible = false
                pendingParkId = result.parkId
                pendingRawUrl = rawUrl
                result
            }
            ParkDeepLinkResult.Unavailable -> {
                // The newest link wins: any park still loading for a
                // previous link is abandoned, so its late outcome can
                // never replace this link's notice or fallback.
                clearPending()
                noticeUrl = rawUrl.takeIf { ParkDeepLink.isPublicHostUrl(it) }
                noticeVisible = true
                result
            }
        }

    /** Leaving the linked park (back, or opening another park) abandons
     * the pending link: a later detail result is never attributed to it. */
    fun onNavigationParkChanged(currentParkId: String) {
        if (pendingParkId != null && currentParkId != pendingParkId) clearPending()
    }

    /** Applies a detail outcome to the pending link. A successful detail
     * for another park is not this link's outcome and changes nothing.
     * Returns true when the failure fallback notice was raised and the
     * shell must clear the park selection. */
    fun onDetailResult(isData: Boolean, loadedParkId: String?): Boolean {
        val pending = pendingParkId ?: return false
        if (isData && loadedParkId != pending) return false
        val raw = pendingRawUrl
        clearPending()
        if (isData) return false
        noticeUrl = raw
        noticeVisible = true
        return true
    }

    /** The user leaves the dedicated state: dismiss button, bottom
     * navigation, or system back (handled by the shell before going back). */
    fun dismissNotice() {
        noticeVisible = false
    }

    private fun clearPending() {
        pendingParkId = null
        pendingRawUrl = null
    }

    companion object {
        val Saver: Saver<ParkDeepLinkCoordinator, List<Any?>> = listSaver(
            save = { listOf(it.noticeUrl, it.noticeVisible, it.pendingParkId, it.pendingRawUrl) },
            restore = { values ->
                ParkDeepLinkCoordinator(
                    noticeUrl = values[0] as? String,
                    noticeVisible = values[1] as? Boolean ?: false,
                    pendingParkId = values[2] as? String,
                    pendingRawUrl = values[3] as? String,
                )
            },
        )
    }
}
