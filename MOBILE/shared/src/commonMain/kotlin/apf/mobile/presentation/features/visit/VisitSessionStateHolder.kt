package apf.mobile.presentation.features.visit

import apf.mobile.application.CatalogResult
import apf.mobile.application.VisitSessions
import apf.mobile.domain.VisitSessionState
import apf.mobile.domain.VisitTarget
import kotlin.uuid.ExperimentalUuidApi
import kotlin.uuid.Uuid
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * State holder for the local visit session panel (IMP-027). Explicit taps
 * only: nothing here creates a session on load — [load] is a local read
 * that recovers the session persisted before a kill, without pack or
 * network. A second start tap while one is running, or while a session is
 * already shown, is ignored here and refused again by the port/store, so a
 * double tap cannot create two sessions (MOB-VIS-01).
 */
internal class VisitSessionStateHolder(
    private val sessions: VisitSessions,
    private val target: VisitTarget,
    private val scope: CoroutineScope,
    /** One fresh gesture ID per intentional ride tap (IMP-029). Injected
     * so tests prove that a replayed gesture is deduplicated while two
     * distinct gestures count two rides. */
    private val newGestureId: () -> String = { newVisitGestureId() },
) {
    private val mutable = MutableStateFlow(VisitSessionUiState())
    val state = mutable.asStateFlow()
    private var job: Job? = null
    private var closed = false

    private fun available() = !closed && scope.isActive && !state.value.busy

    fun load() {
        if (!available() || state.value.loaded) return
        mutable.update { it.copy(busy = true, failed = false) }
        execute {
            when (val result = sessions.current()) {
                is CatalogResult.Data -> {
                    mutable.update {
                        it.copy(session = result.value, loaded = true, failed = false)
                    }
                    // IMP-029: recover the committed ride occurrences of
                    // the restored session by local read only, so counters
                    // after a kill reflect the stored journal exactly.
                    val restored = result.value
                    if (restored != null) {
                        when (val rideResult = sessions.rides(restored.id)) {
                            is CatalogResult.Data -> mutable.update { it.copy(rides = rideResult.value) }
                            else -> mutable.update { it.copy(failed = true) }
                        }
                    }
                }
                // A failed read does NOT latch `loaded` (IMP-028 review):
                // since IMP-028 this holder lives for the whole shell, so
                // a transient failure must stay retryable — any surface
                // calling load() again (on recomposition, on return) runs
                // the read again instead of the failure becoming permanent
                // until process death. `loaded` only ever means « a read
                // succeeded », which is also what gates the start action:
                // no start is offered on an unread store.
                else -> mutable.update { it.copy(failed = true) }
            }
        }
    }

    fun start() {
        // Double-tap guard: an active/paused session is already shown, or a
        // start is already running; the port would return the same session
        // anyway. A recovered draft is the one case start must still serve:
        // the tap explicitly activates that exact draft, never a new one.
        val shown = state.value.session
        if (!available() || (shown != null && shown.state != VisitSessionState.DRAFT)) return
        mutable.update { it.copy(busy = true, failed = false) }
        execute {
            when (val result = sessions.start(target)) {
                is CatalogResult.Data -> mutable.update {
                    it.copy(session = result.value, loaded = true, failed = false)
                }
                else -> mutable.update { it.copy(failed = true) }
            }
        }
    }

    /**
     * Records one ride for [itemId] (IMP-029). Only an ACTIVE shown
     * session records: on a paused session the tap is refused here (the
     * panel shows the paused hint) and again by the port. The gesture ID
     * is generated once per call — one call is one intentional tap — and
     * the occurrence joins the state ONLY from the port result, after its
     * commit: a failure leaves the shown rides and counters untouched.
     */
    fun recordRide(itemId: String, itemName: String) {
        val current = state.value.session ?: return
        if (!available() || current.state != VisitSessionState.ACTIVE) return
        val gestureId = newGestureId()
        mutable.update { it.copy(busy = true, failed = false) }
        execute {
            when (val result = sessions.recordRide(current.id, itemId, itemName, gestureId)) {
                is CatalogResult.Data -> mutable.update {
                    // A replayed gesture returns the already shown
                    // occurrence: never list it twice.
                    if (it.rides.any { ride -> ride.id == result.value.id }) it.copy(failed = false)
                    else it.copy(rides = it.rides + result.value, failed = false)
                }
                else -> mutable.update { it.copy(failed = true) }
            }
        }
    }

    /** Undoes the latest recorded occurrence of [itemId], by its exact
     * stored ID (IMP-029): another occurrence of the same item, recorded
     * earlier, is never touched. */
    fun undoLastRide(itemId: String) {
        val current = state.value.session ?: return
        val last = state.value.ridesOf(itemId).lastOrNull() ?: return
        if (!available() || current.state != VisitSessionState.ACTIVE) return
        mutable.update { it.copy(busy = true, failed = false) }
        execute {
            when (val result = sessions.undoRide(last.id)) {
                is CatalogResult.Data -> mutable.update {
                    it.copy(rides = it.rides.filterNot { ride -> ride.id == result.value.id },
                        failed = false)
                }
                else -> mutable.update { it.copy(failed = true) }
            }
        }
    }

    fun pause() = act(VisitSessionState.ACTIVE) { id -> sessions.pause(id) }
    fun resume() = act(VisitSessionState.PAUSED) { id -> sessions.resume(id) }
    fun finish() = act(VisitSessionState.PAUSED, VisitSessionState.ACTIVE) { id -> sessions.finish(id) }

    private fun act(vararg from: VisitSessionState,
                    action: suspend (String) -> CatalogResult<apf.mobile.domain.VisitSession>) {
        val current = state.value.session ?: return
        if (!available() || current.state !in from) return
        mutable.update { it.copy(busy = true, failed = false) }
        execute {
            when (val result = action(current.id)) {
                is CatalogResult.Data -> mutable.update {
                    if (result.value.state == VisitSessionState.FINISHED) {
                        it.copy(session = null, rides = emptyList(), failed = false)
                    } else {
                        it.copy(session = result.value, failed = false)
                    }
                }
                else -> mutable.update { it.copy(failed = true) }
            }
        }
    }

    private fun execute(block: suspend () -> Unit) {
        job = scope.launch(start = CoroutineStart.UNDISPATCHED) {
            try {
                block()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                if (!closed) mutable.update { it.copy(failed = true) }
            } finally {
                if (!closed) mutable.update { it.copy(busy = false) }
            }
        }
    }

    fun close() {
        closed = true
        job?.cancel()
        mutable.value = VisitSessionUiState()
    }
}

/** Fresh random gesture ID for one intentional ride tap (IMP-029). */
@OptIn(ExperimentalUuidApi::class)
internal fun newVisitGestureId(): String = Uuid.random().toString()
