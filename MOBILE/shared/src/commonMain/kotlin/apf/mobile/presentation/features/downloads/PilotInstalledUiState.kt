package apf.mobile.presentation.features.downloads

import apf.mobile.application.OfflineInstalledCopy
import apf.mobile.application.OfflineParkSummary

internal data class PilotInstalledUiState(
    val installed: OfflineInstalledCopy? = null,
    val summary: OfflineParkSummary? = null,
    val confirm: Boolean = false,
    val busy: Boolean = false,
    val status: PilotUiStatus? = null,
)
