package apf.mobile.presentation.diagnostics

import apf.mobile.application.PilotDeviceEnrollment
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class PilotDeviceStateHolderTest {
    private class Device : PilotDeviceEnrollment {
        var calls = 0
        var result: String? = "public-key"
        var fail = false
        var gate: CompletableDeferred<Unit>? = null
        override suspend fun enrollFirstInstallation(): String? {
            calls++
            gate?.await()
            check(!fail)
            return result
        }
    }

    @Test fun successExposesEnrolledAndPublicKeyThenCloseClears() = runTest {
        val device = Device()
        val holder = PilotDeviceStateHolder(device, this)
        assertEquals(PilotDeviceUiState(), holder.state.value)
        holder.enroll()
        assertEquals(PilotDeviceUiState(enrolled = true, publicKey = "public-key"), holder.state.value)
        assertEquals(1, device.calls)
        holder.close()
        assertEquals(PilotDeviceUiState(), holder.state.value)
        holder.enroll()
        assertEquals(1, device.calls)
    }

    @Test fun successWithoutDeviceKeyIsEnrolledWithoutKey() = runTest {
        val device = Device().apply { result = null }
        val holder = PilotDeviceStateHolder(device, this)
        holder.enroll()
        assertEquals(PilotDeviceUiState(enrolled = true), holder.state.value)
        holder.close()
    }

    @Test fun failureIsExplicitAndRetryClearsIt() = runTest {
        val device = Device().apply { fail = true }
        val holder = PilotDeviceStateHolder(device, this)
        holder.enroll()
        assertEquals(PilotDeviceUiState(failed = true, failureCode = "IllegalStateException"), holder.state.value)
        device.fail = false
        holder.enroll()
        assertEquals(PilotDeviceUiState(enrolled = true, publicKey = "public-key"), holder.state.value)
        assertEquals(2, device.calls)
        holder.close()
    }

    @Test fun busyTapIsIgnoredAndCloseCancelsInFlightEnrolment() = runTest {
        val device = Device().apply { gate = CompletableDeferred() }
        val holder = PilotDeviceStateHolder(device, this)
        holder.enroll()
        assertTrue(holder.state.value.busy)
        holder.enroll()
        assertEquals(1, device.calls)
        holder.close()
        assertEquals(PilotDeviceUiState(), holder.state.value)
        device.gate?.complete(Unit)
        assertFalse(holder.state.value.enrolled)
        assertEquals(PilotDeviceUiState(), holder.state.value)
    }
}
