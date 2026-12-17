package apf.mobile.presentation.diagnostics

import apf.mobile.application.PilotDeviceEnrollment
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/** Owned by the Dev diagnostics panel. Explicit enrolment tap only: the
 * holder serializes the asynchronous enrolment on the owning presentation
 * scope, owns cancellation and exposes one immutable UI state. Closing the
 * holder cancels any in-flight enrolment and clears the displayed result,
 * including the public key. */
internal class PilotDeviceStateHolder(
    private val device: PilotDeviceEnrollment,
    private val scope: CoroutineScope,
) {
    private val mutable = MutableStateFlow(PilotDeviceUiState())
    val state = mutable.asStateFlow()
    private var job: Job? = null
    private var closed = false

    fun enroll() {
        if (closed || !scope.isActive || state.value.busy) return
        mutable.value = PilotDeviceUiState(busy = true)
        job = scope.launch(start = CoroutineStart.UNDISPATCHED) {
            try {
                val publicKey = device.enrollFirstInstallation()
                currentCoroutineContext().ensureActive()
                if (!closed) mutable.update {
                    it.copy(enrolled = true, publicKey = publicKey)
                }
            } catch (cancelled: CancellationException) {
                if (!closed) mutable.value = PilotDeviceUiState()
                throw cancelled
            } catch (failure: Exception) {
                if (!closed) mutable.value = PilotDeviceUiState(busy = true, failed = true,
                    failureCode = failure.message?.takeIf { it.startsWith("pilot_enrollment_") }
                        ?: failure::class.simpleName)
            } finally {
                if (!closed) mutable.update { it.copy(busy = false) }
            }
        }
    }

    fun close() {
        closed = true
        job?.cancel()
        mutable.value = PilotDeviceUiState()
    }
}
