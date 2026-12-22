package apf.mobile.presentation.features.downloads

import apf.mobile.application.*
import apf.mobile.domain.VisitTarget
import apf.mobile.presentation.features.visit.VisitSessionStateHolder
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/** Owned by the Moi route. Explicit actions only. Selections are one-shot:
 * refreshing, opening or removing invalidates the previously displayed selection.
 * Actions are serialized on the owning presentation scope.
 */
internal class PilotInstalledStateHolder(
    private val downloads: OfflineDownloads,
    private val scope: CoroutineScope,
) {
    private val mutable = MutableStateFlow(PilotInstalledUiState())
    val state = mutable.asStateFlow()
    val parkName: String get() = downloads.parkName
    val parkId: String get() = downloads.parkId

    /**
     * The single visit-session holder for this screen (IMP-027), created
     * once here — not per composable — from the composition's port and
     * park ID, on this holder's own presentation scope. Both surfaces that
     * can show the session consume this exact instance, so their state can
     * never diverge: the recovery surface in the downloads panel (an
     * EXISTING session only, reachable with no pack summary at all) and
     * the catalogue surface (the only one allowed to start a NEW session,
     * from the verified pack). Creating it touches no pack state: loading
     * it is a local read of the dedicated session database only.
     */
    val visitHolder: VisitSessionStateHolder? = downloads.visitSessions?.let { sessions ->
        VisitSessionStateHolder(sessions, VisitTarget.park(downloads.parkId), scope)
    }
    private var job: Job? = null
    private var closed = false

    private fun available() = !closed && scope.isActive && !state.value.busy

    private fun execute(failureStatus: PilotUiStatus = PilotUiStatus.FAILED, block: suspend () -> Unit) {
        job = scope.launch(start = CoroutineStart.UNDISPATCHED) {
            try { block() }
            catch (cancelled: CancellationException) { throw cancelled }
            catch (_: Exception) { if (!closed) mutable.value = PilotInstalledUiState(busy = true, status = failureStatus) }
            finally { if (!closed) mutable.update { it.copy(busy = false) } }
        }
    }

    fun refresh() {
        if (!available()) return
        val pending = state.value.status == PilotUiStatus.CLEANUP_PENDING ||
            state.value.installed?.cleanupPending == true
        val failure = if (pending) PilotUiStatus.CLEANUP_PENDING else PilotUiStatus.FAILED
        mutable.value = PilotInstalledUiState(busy = true, status = if (pending) failure else null)
        execute(failure) {
            val result = downloads.installed()
            currentCoroutineContext().ensureActive()
            when (result) {
                is CatalogResult.Data -> mutable.update {
                    it.copy(installed = result.value, status = when {
                        result.value == null -> PilotUiStatus.NO_COPY
                        result.value.cleanupPending -> PilotUiStatus.CLEANUP_PENDING
                        else -> null
                    })
                }
                else -> mutable.update { it.copy(status = failure) }
            }
        }
    }

    fun open() {
        val current = state.value
        val copy = current.installed ?: return
        if (!available() || current.confirm || !copy.usable || copy.cleanupPending) return
        mutable.value = PilotInstalledUiState(busy = true)
        execute {
            val result = downloads.openInstalled(copy)
            currentCoroutineContext().ensureActive()
            when (result) {
                is CatalogResult.Data -> mutable.update { it.copy(summary = result.value) }
                else -> mutable.update { it.copy(status = PilotUiStatus.FAILED) }
            }
        }
    }

    fun requestRemoval() {
        if (available() && state.value.installed != null) mutable.update { it.copy(confirm = true) }
    }

    fun cancelRemoval() {
        if (available()) mutable.update { it.copy(confirm = false) }
    }

    fun confirmRemoval() {
        val current = state.value
        val copy = current.installed ?: return
        if (!available() || !current.confirm) return
        mutable.value = PilotInstalledUiState(busy = true)
        execute {
            val result = downloads.remove(copy)
            currentCoroutineContext().ensureActive()
            when (result) {
                is CatalogResult.Data -> {
                    mutable.update { it.copy(status = if (result.value) PilotUiStatus.CLEANUP_PENDING else PilotUiStatus.REMOVED) }
                    if (result.value) {
                        // Only a new inspection may authorize the residual cleanup.
                        // Preserve the cleanup warning if this inspection fails.
                        try {
                            val refreshed = downloads.installed()
                            currentCoroutineContext().ensureActive()
                            if (refreshed is CatalogResult.Data) mutable.update { it.copy(installed = refreshed.value) }
                        } catch (cancelled: CancellationException) { throw cancelled }
                        catch (_: Exception) { /* refresh is available to the user */ }
                    }
                }
                else -> mutable.update { it.copy(status = PilotUiStatus.FAILED) }
            }
        }
    }

    fun close() {
        closed = true
        visitHolder?.close()
        job?.cancel()
        mutable.value = PilotInstalledUiState()
    }
}
