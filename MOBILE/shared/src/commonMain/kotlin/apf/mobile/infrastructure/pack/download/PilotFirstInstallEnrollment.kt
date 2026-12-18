package apf.mobile.infrastructure.pack.download

import apf.mobile.infrastructure.pack.local.ManagedLocalPilotPackStore

/**
 * Guarded first-install initialization of the authenticated withdrawal
 * history, reachable only from the explicit enrolment action. An already
 * authenticated history (empty sentinel or receipt) is left untouched. A
 * missing history is initialized only when nothing proves a prior
 * installation (installed/previous copy, cleanup pending, accepted
 * high-water or restrictions already known in this process); otherwise the
 * missing historical state is never reset and enrolment fails closed.
 * Refresh, restore and pack opening never call this.
 */
internal class PilotFirstInstallEnrollment(
    private val readAuthenticated: suspend () -> ByteArray?,
    private val initializeNewInstallation: suspend () -> Boolean,
    private val hasPriorInstallationEvidence: suspend () -> Boolean,
) {
    suspend fun ensureWithdrawalHistory(): Boolean {
        if (readAuthenticated() != null) return true
        if (hasPriorInstallationEvidence()) return false
        // A concurrent explicit enrolment may commit first; the authenticated
        // read afterwards decides, never the initialization result alone.
        initializeNewInstallation()
        return readAuthenticated() != null
    }
}

/** Shared Android/iOS wiring: any retained pack state or restriction already
 * known in this process proves a prior installation. */
internal fun pilotFirstInstallEnrollment(
    readAuthenticated: suspend () -> ByteArray?,
    initializeNewInstallation: suspend () -> Boolean,
    store: ManagedLocalPilotPackStore,
    hasKnownWithdrawals: () -> Boolean,
): PilotFirstInstallEnrollment = PilotFirstInstallEnrollment(
    readAuthenticated, initializeNewInstallation,
) {
    val management = store.managementSnapshot()
    hasKnownWithdrawals() || management.cleanupPending ||
        management.state.active != null || management.state.previous != null ||
        management.state.highWater > 0
}
