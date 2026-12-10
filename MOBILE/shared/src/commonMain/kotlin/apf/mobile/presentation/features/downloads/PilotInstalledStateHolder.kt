package apf.mobile.presentation.features.downloads

import apf.mobile.application.*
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
    private var job: Job? = null
    private var closed = false

    private fun available() = !closed && scope.isActive && !state.value.busy

    private fun execute(block: suspend () -> Unit) {
        job = scope.launch(start = CoroutineStart.UNDISPATCHED) {
            try { block() }
            catch (cancelled: CancellationException) { throw cancelled }
            catch (_: Exception) { mutable.value = PilotInstalledUiState(busy = true, status = PilotUiStatus.FAILED) }
            finally { mutable.update { it.copy(busy = false) } }
        }
    }

    fun refresh() {
        if (!available()) return
        mutable.value = PilotInstalledUiState(busy = true)
        execute {
            when (val result = downloads.installed()) {
                is CatalogResult.Data -> mutable.update {
                    it.copy(installed = result.value, status = if (result.value == null) PilotUiStatus.NO_COPY else null)
                }
                else -> mutable.update { it.copy(status = PilotUiStatus.FAILED) }
            }
        }
    }

    fun open() {
        val current = state.value
        val copy = current.installed ?: return
        if (!available() || current.confirm || !copy.usable || copy.cleanupPending) return
        mutable.value = PilotInstalledUiState(busy = true)
        execute {
            when (val result = downloads.openInstalled(copy)) {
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
            when (val result = downloads.remove(copy)) {
                is CatalogResult.Data -> {
                    mutable.update { it.copy(status = if (result.value) PilotUiStatus.CLEANUP_PENDING else PilotUiStatus.REMOVED) }
                    if (result.value) {
                        // Only a new inspection may authorize the residual cleanup.
                        // Preserve the cleanup warning if this inspection fails.
                        try {
                            val refreshed = downloads.installed()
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
        job?.cancel()
        mutable.value = PilotInstalledUiState()
    }
}
