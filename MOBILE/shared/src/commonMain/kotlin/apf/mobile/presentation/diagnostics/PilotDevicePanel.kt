package apf.mobile.presentation.diagnostics

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import apf.mobile.application.PilotDeviceEnrollment
import apf.mobile.presentation.designsystem.components.*
import apf.mobile.resources.*
import org.jetbrains.compose.resources.stringResource

/** Explicit enrolment tap only: initializes a first installation locally and
 * displays its public key when it has one. Never copy or include the key in
 * diagnostic reports automatically. The panel only renders the holder state
 * and relays the tap; [PilotDeviceStateHolder] owns the async work. */
@Composable
internal fun PilotDevicePanel(device: PilotDeviceEnrollment) {
    val scope = rememberCoroutineScope()
    val holder = remember(device, scope) { PilotDeviceStateHolder(device, scope) }
    DisposableEffect(holder) { onDispose { holder.close() } }
    val state by holder.state.collectAsState()
    ApfPanel(Modifier.testTag("dev:pilot-device")) {
        ApfHeading(stringResource(Res.string.pilot_device_title))
        Text(stringResource(Res.string.pilot_device_hint))
        ApfAction(stringResource(Res.string.pilot_device_show), !state.busy, holder::enroll,
            primary = false, modifier = Modifier.fillMaxWidth().testTag("dev:pilot-device:show"))
        if (state.enrolled) Text(stringResource(Res.string.pilot_device_enrolled),
            Modifier.testTag("dev:pilot-device:enrolled"))
        state.publicKey?.let { SelectionContainer { Text(it, Modifier.testTag("dev:pilot-device:key")) } }
        if (state.failed) Text(stringResource(Res.string.pilot_device_failed))
        state.failureCode?.let { Text(it, Modifier.testTag("dev:pilot-device:failure")) }
    }
}
