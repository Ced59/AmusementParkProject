package apf.mobile.infrastructure.contract.pack

import kotlin.time.Instant

/**
 * Restrictions persist independently of UTC. New installs require a live
 * in-process challenge; reading an already accepted pack uses the visit lease
 * (owner decision 2026-12-16) with known restrictions only. Read-only
 * restoration never silently issues a network request.
 */
internal class PilotWithdrawalTrust(
    private val pinned: PinnedPilotTrust,
    private val session: PilotWithdrawalSession,
) {
    fun trust(): PackTrustSnapshot =
        pinned.trust().withWithdrawals(session.knownSnapshot()?.revisionIds.orEmpty())

    fun policy(highWater: Long): PackValidationContext {
        val base = pinned.policy(highWater)
        val current = checkNotNull(session.freshSnapshot()) { "pilot_withdrawals_unavailable" }
        require(current.parkId == base.parkId && current.isFreshAt(PilotTrustedTime(base.notBeforeTime, base.now)))
        val revoked = base.revokedRevisionIds + current.revisionIds
        require(revoked.size <= 128)
        return base.copy(revokedRevisionIds = revoked)
    }

    /**
     * Lease read context: cryptographic acceptance evaluated at [issuedUtc],
     * restrictions are everything known to this device (pinned + historical +
     * fresh when present). No freshness window on this path; a withdrawal
     * learned later still applies at the next reconnection.
     */
    fun leasePolicy(highWater: Long, issuedUtc: Instant): PackValidationContext {
        val base = pinned.policyAt(highWater, issuedUtc)
        val known = session.knownSnapshot()
        require(known == null || known.parkId == base.parkId)
        val revoked = base.revokedRevisionIds + known?.revisionIds.orEmpty()
        require(revoked.size <= 128)
        return base.copy(revokedRevisionIds = revoked)
    }

    /** Fresh proof coordinates for issuing/renewing a lease; null when not fresh. */
    fun leaseIssuance(): Pair<Instant, Long>? {
        val current = session.freshSnapshot() ?: return null
        return current.issued to current.sequence
    }
}
