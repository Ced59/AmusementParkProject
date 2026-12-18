package apf.mobile.presentation.diagnostics

/** Immutable enrolment state rendered by [PilotDevicePanel]. [publicKey] is
 * display-only, present solely after a successful explicit enrolment tap on a
 * platform with a device key; it is never persisted by the presentation. */
internal data class PilotDeviceUiState(
    val busy: Boolean = false,
    val enrolled: Boolean = false,
    val publicKey: String? = null,
    val failed: Boolean = false,
    val failureCode: String? = null,
)
