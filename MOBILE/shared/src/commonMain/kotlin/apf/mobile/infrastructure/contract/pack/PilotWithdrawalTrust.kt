package apf.mobile.infrastructure.contract.pack

/**
 * Restrictions persist independently of UTC. Until an offline lease is
 * approved, only a live in-process challenge can satisfy the policy.
 * Read-only restoration never silently issues a network request.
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
}
