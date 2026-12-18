package apf.mobile.presentation.features.downloads

import apf.mobile.application.OfflineDownloadOffer
import apf.mobile.application.OfflineDownloadProgress

internal enum class PilotUiStatus { UNAVAILABLE, FAILED, PAUSED, INSTALLED, NO_COPY, REMOVED, CLEANUP_PENDING }

internal data class PilotDownloadUiState(
    val offer: OfflineDownloadOffer? = null,
    val busy: Boolean = false,
    val allowMetered: Boolean = false,
    val status: PilotUiStatus? = null,
    val phase: OfflineDownloadProgress? = null,
)
