package apf.mobile.presentation.features.downloads

import apf.mobile.application.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/** Owned by the park detail route, never a virtualized list item. Actions are
 * serialized by the presentation scope; progress updates can arrive from IO.
 */
internal class PilotDownloadStateHolder(
    private val downloads: OfflineDownloads,
    private val scope: CoroutineScope,
) {
    private val mutable = MutableStateFlow(PilotDownloadUiState())
    val state = mutable.asStateFlow()
    private var job: Job? = null
    private var closed = false

    fun inspect() {
        if (closed || !scope.isActive || state.value.busy || state.value.offer != null) return
        mutable.value = PilotDownloadUiState(busy = true)
        job = scope.launch(start = CoroutineStart.UNDISPATCHED) {
            try {
                val result = downloads.inspect()
                currentCoroutineContext().ensureActive()
                when (result) {
                    is CatalogResult.Data -> mutable.update {
                        it.copy(offer = result.value, status = if (result.value == null) PilotUiStatus.UNAVAILABLE else null)
                    }
                    else -> mutable.update { it.copy(status = PilotUiStatus.FAILED) }
                }
            } catch (cancelled: CancellationException) {
                if (!closed) mutable.update { it.copy(offer = null, status = PilotUiStatus.PAUSED) }
                throw cancelled
            } catch (_: Exception) {
                if (!closed) mutable.update { it.copy(offer = null, status = PilotUiStatus.FAILED) }
            } finally { if (!closed) mutable.update { it.copy(busy = false) } }
        }
    }

    fun toggleMetered() {
        if (!closed && !state.value.busy && state.value.offer != null)
            mutable.update { it.copy(allowMetered = !it.allowMetered) }
    }

    fun cancelOffer() {
        if (!closed && !state.value.busy)
            mutable.update { it.copy(offer = null, allowMetered = false) }
    }

    fun confirm() {
        val current = state.value
        val offer = current.offer ?: return
        if (closed || !scope.isActive || current.busy) return
        mutable.value = current.copy(busy = true, status = null, phase = OfflineDownloadProgress.Checking)
        job = scope.launch(start = CoroutineStart.UNDISPATCHED) {
            try {
                val operation = currentCoroutineContext()
                val result = downloads.download(offer, current.allowMetered) { progress ->
                    mutable.update { if (operation.isActive && it.busy) it.copy(phase = progress) else it }
                }
                operation.ensureActive()
                val status = when (result) {
                    is CatalogResult.Data -> PilotUiStatus.INSTALLED
                    else -> PilotUiStatus.FAILED
                }
                mutable.update { it.copy(status = status) }
            } catch (cancelled: CancellationException) {
                if (!closed) mutable.update { it.copy(status = PilotUiStatus.PAUSED) }
                throw cancelled
            } catch (_: Exception) {
                if (!closed) mutable.update { it.copy(status = PilotUiStatus.FAILED) }
            } finally {
                if (!closed) mutable.update { it.copy(offer = null, allowMetered = false, busy = false, phase = null) }
            }
        }
    }

    fun pause() { job?.cancel() }
    fun close() {
        closed = true
        job?.cancel()
        mutable.value = PilotDownloadUiState()
    }
}
