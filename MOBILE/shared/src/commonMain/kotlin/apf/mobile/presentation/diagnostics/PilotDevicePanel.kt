package apf.mobile.presentation.diagnostics

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import apf.mobile.application.PilotDeviceEnrollment
import apf.mobile.presentation.designsystem.components.*
import apf.mobile.resources.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

/** Explicit enrolment tap only: initializes a first installation locally and
 * displays its public key when it has one. Never copy or include the key in
 * diagnostic reports automatically. */
@Composable
internal fun PilotDevicePanel(device: PilotDeviceEnrollment) {
    key(device) {
        val scope = rememberCoroutineScope()
        var busy by remember { mutableStateOf(false) }
        var failed by remember { mutableStateOf(false) }
        var enrolled by remember { mutableStateOf(false) }
        var publicKey by remember { mutableStateOf<String?>(null) }
        ApfPanel(Modifier.testTag("dev:pilot-device")) {
            ApfHeading(stringResource(Res.string.pilot_device_title))
            Text(stringResource(Res.string.pilot_device_hint))
            ApfAction(stringResource(Res.string.pilot_device_show), !busy, {
                if (!busy) {
                    busy = true
                    failed = false
                    enrolled = false
                    publicKey = null
                    scope.launch {
                        try {
                            publicKey = device.enrollFirstInstallation()
                            enrolled = true
                        }
                        catch (cancelled: CancellationException) { throw cancelled }
                        catch (_: Exception) { failed = true }
                        finally { busy = false }
                    }
                }
            }, primary = false, modifier = Modifier.fillMaxWidth().testTag("dev:pilot-device:show"))
            if (enrolled) Text(stringResource(Res.string.pilot_device_enrolled),
                Modifier.testTag("dev:pilot-device:enrolled"))
            publicKey?.let { SelectionContainer { Text(it, Modifier.testTag("dev:pilot-device:key")) } }
            if (failed) Text(stringResource(Res.string.pilot_device_failed))
        }
    }
}
