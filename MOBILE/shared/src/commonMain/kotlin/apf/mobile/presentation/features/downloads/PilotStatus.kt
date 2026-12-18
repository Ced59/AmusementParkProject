package apf.mobile.presentation.features.downloads

import androidx.compose.runtime.Composable
import apf.mobile.presentation.designsystem.components.ApfStatus
import apf.mobile.resources.*
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun PilotStatus(status: PilotUiStatus) {
    val label = when (status) {
        PilotUiStatus.UNAVAILABLE -> Res.string.pilot_unavailable
        PilotUiStatus.FAILED -> Res.string.pilot_failed
        PilotUiStatus.PAUSED -> Res.string.pilot_paused
        PilotUiStatus.INSTALLED -> Res.string.pilot_installed
        PilotUiStatus.NO_COPY -> Res.string.pilot_no_copy
        PilotUiStatus.REMOVED -> Res.string.pilot_removed
        PilotUiStatus.CLEANUP_PENDING -> Res.string.pilot_cleanup_pending
    }
    ApfStatus(stringResource(label), error = status == PilotUiStatus.FAILED)
}
