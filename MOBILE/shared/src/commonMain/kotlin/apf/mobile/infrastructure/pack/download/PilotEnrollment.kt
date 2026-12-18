package apf.mobile.infrastructure.pack.download

import apf.mobile.application.PilotDeviceEnrollment
import kotlinx.coroutines.CancellationException

/** Stage-tagged enrolment failure for the Dev panel: the stage code is
 * shown verbatim so a physical failure is diagnosable from a screenshot
 * instead of one undifferentiated "unavailable" message. */
internal class PilotEnrollmentFailure(
    val stage: String,
    cause: Throwable? = null,
) : IllegalStateException("pilot_enrollment_$stage", cause)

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
        val history = try {
            firstInstall.ensureWithdrawalHistory()
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (failure: Exception) {
            throw PilotEnrollmentFailure("history_${failure::class.simpleName}", failure)
        }
        if (!history) throw PilotEnrollmentFailure("history_unavailable")
        return try {
            publicKeyForRegistration?.invoke()
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (failure: Exception) {
            throw PilotEnrollmentFailure("device_key_${failure::class.simpleName}", failure)
        }
    }
}
