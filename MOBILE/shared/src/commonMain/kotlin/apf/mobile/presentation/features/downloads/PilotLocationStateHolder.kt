package apf.mobile.presentation.features.downloads

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/** Dedicated state holder for the foreground GPS tracking (IMP-024), as
 * required for nontrivial asynchronous screen state: it owns the user
 * intent (locate / centre / stop), the immutable UI state and every
 * transition, while the platform adapter only feeds it fixes, refusals
 * and provider events. Composables render [state] and emit actions; they
 * never drive providers, sensors or lifecycle themselves. The position
 * lives here in memory only and is forgotten on stop, refusal or when
 * the map is hidden. */
internal class PilotLocationStateHolder {
    var state by mutableStateOf(PilotLocationUiState())
        private set

    /** True between the explicit "locate me" tap and a stop, a refusal or
     * the map being hidden. Drives foreground resume: updates restart
     * only while the user still wants them. */
    var desired by mutableStateOf(false)
        private set

    var locateRequests by mutableStateOf(0)
        private set
    var centerRequests by mutableStateOf(0)
        private set
    var stopRequests by mutableStateOf(0)
        private set

    // Requests already handled by a surface: recreating the map (list ->
    // map) must never replay an old locate, stop or centre action, and
    // never relaunch a permission request without a fresh tap.
    private var handledLocateRequests = 0
    private var handledCenterRequests = 0
    private var handledStopRequests = 0

    fun consumeLocateRequest(): Boolean {
        if (locateRequests <= handledLocateRequests) return false
        handledLocateRequests = locateRequests
        return true
    }

    fun consumeCenterRequest(): Boolean {
        if (centerRequests <= handledCenterRequests) return false
        handledCenterRequests = centerRequests
        return true
    }

    fun consumeStopRequest(): Boolean {
        if (stopRequests <= handledStopRequests) return false
        handledStopRequests = stopRequests
        return true
    }

    fun requestLocate() {
        desired = true
        locateRequests++
    }

    fun requestCenter() {
        centerRequests++
    }

    /** Explicit stop, or the map being hidden: intent ends, updates are
     * told to cease and the position is forgotten. */
    fun stop() {
        desired = false
        stopRequests++
        state = PilotLocalLocationState.onStopped()
    }

    /** Surface left composition without an explicit stop (screen exit):
     * intent ends so nothing restarts behind the user's back. */
    fun onSurfaceHidden() {
        desired = false
    }

    /** A (re)start of tracking always clears any previous position first:
     * a fix from before a background pause is stale and must never be
     * presented as current while waiting for a fresh one. */
    fun beginSearch() {
        state = PilotLocationUiState(PilotLocationStatus.Locating)
    }

    fun onFix(position: PilotUserPosition) {
        state = PilotLocalLocationState.onFix(position)
    }

    fun onDenied() {
        desired = false
        state = PilotLocalLocationState.onDenied()
    }

    fun onProviderOff() {
        state = PilotLocalLocationState.onProviderOff()
    }

    fun onNoFix() {
        state = PilotLocalLocationState.onNoFix(state)
    }

    fun onUnavailable() {
        desired = false
        state = PilotLocationUiState(PilotLocationStatus.Unavailable)
    }
}
