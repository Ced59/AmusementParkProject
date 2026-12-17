package apf.mobile.infrastructure.pack.download

import apf.mobile.application.PilotDeviceEnrollment

/**
 * Explicit enrolment composition shared by Android and iOS: initialize the
 * first-install withdrawal history first, then expose the device public key
 * when the platform has one (Android). iOS has no device key yet, so its
 * enrolment only initializes the local history and returns null. When the
 * history cannot be proven or safely initialized, no key is created or
 * shown and enrolment fails closed.
 */
internal class PilotEnrollment(
    private val firstInstall: PilotFirstInstallEnrollment,
    private val publicKeyForRegistration: (suspend () -> String)? = null,
) : PilotDeviceEnrollment {
    override suspend fun enrollFirstInstallation(): String? {
        check(firstInstall.ensureWithdrawalHistory()) { "pilot_enrollment_unavailable" }
        return publicKeyForRegistration?.invoke()
    }
}
