package apf.mobile.infrastructure.pack.download

import apf.mobile.infrastructure.pack.local.PackNetwork
import apf.mobile.infrastructure.pack.local.PilotPrivateFile
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.getAndUpdate
import kotlinx.coroutines.flow.update
import platform.Network.*
import platform.darwin.dispatch_queue_create

/** Network.framework observes the default path without making a network request.
 * Until the first callback, and after close, admission is unknown. A satisfied
 * path is not a guarantee of internet reachability or TLS success.
 */
@OptIn(ExperimentalForeignApi::class)
internal class IosPilotAdmission(private val privateBase: PilotPrivateFile) {
    private val state = MutableStateFlow<PackNetwork?>(PackNetwork.UNKNOWN)
    private val monitor = checkNotNull(nw_path_monitor_create())

    init {
        try {
            val current = state
            nw_path_monitor_set_update_handler(monitor) { path ->
                val next = if (path == null) PackNetwork.UNKNOWN else {
                    val status = nw_path_get_status(path)
                    classifyIosPilotNetwork(
                        satisfied = status == nw_path_status_satisfied,
                        unsatisfied = status == nw_path_status_unsatisfied,
                        expensive = nw_path_is_expensive(path),
                        constrained = nw_path_is_constrained(path),
                    )
                }
                // A late callback cannot reopen a closed admission source.
                current.update { if (it == null) null else next }
            }
            nw_path_monitor_set_queue(monitor, checkNotNull(dispatch_queue_create("apf.pilot.admission", null)))
            nw_path_monitor_start(monitor)
        } catch (failure: Throwable) {
            state.value = null
            nw_path_monitor_cancel(monitor)
            throw failure
        }
    }

    fun sample(allowMetered: Boolean): PilotPackAdmission {
        val network = state.value ?: PackNetwork.UNKNOWN
        val free = try {
            privateBase.usableSpace.takeIf { it >= 0L }
        } catch (_: Exception) {
            null
        }
        // Treat an observed change during the filesystem read as unknown.
        return PilotPackAdmission(if (state.value == network) network else PackNetwork.UNKNOWN,
            allowMetered, free)
    }

    fun close() {
        if (state.getAndUpdate { null } != null) nw_path_monitor_cancel(monitor)
    }
}

/** Low Data Mode and expensive connections both require explicit consent. */
internal fun classifyIosPilotNetwork(satisfied: Boolean, unsatisfied: Boolean,
                                     expensive: Boolean, constrained: Boolean): PackNetwork = when {
    satisfied && unsatisfied -> PackNetwork.UNKNOWN
    unsatisfied -> PackNetwork.OFFLINE
    !satisfied -> PackNetwork.UNKNOWN
    expensive || constrained -> PackNetwork.METERED
    else -> PackNetwork.UNMETERED
}
