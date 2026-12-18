package apf.mobile.infrastructure.contract.pack

/**
 * Local-only restore before inspecting or opening an already accepted pack.
 * The authenticated UTC anchor is restored first (same-boot receipt where the
 * platform persists one) so the visit-lease expiry check sees authenticated
 * time after a process restart, without any network request. Anchor restore
 * is best-effort: an unavailable anchor (reboot, expired receipt, memory-only
 * platform) never refuses the lease by itself, which then falls back to the
 * wall clock bounded by the persisted last observed instant. Only the
 * withdrawal-history recheck decides the result: an unproven history stays
 * fail-closed, exactly as before.
 */
internal suspend fun restorePilotLocalTrust(
    clock: PilotUtcSession,
    withdrawals: PilotWithdrawalSession,
): Boolean {
    clock.restore()
    return withdrawals.recheckLocal()
}
