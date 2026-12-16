package apf.mobile.infrastructure.pack.local

import apf.mobile.infrastructure.contract.pack.PackSchemaValidator
import kotlin.time.Instant

/**
 * Locally issued record of an already-proven online acceptance (owner decision
 * 2026-12-16): the exact installed revision stays readable offline, process and
 * device restarts included, until pack expiry. A server withdrawal takes effect
 * on this device at reconnection (fresh proof) or at expiry. The lease creates
 * no new right; cryptographic acceptance is still evaluated online at install
 * and at every successful refresh, fail-closed.
 */
internal data class PilotVisitLease(
    val identity: LocalPackIdentity,
    val deviceKeySha256: String,
    val issuedUtc: String,
    val expiresUtc: String,
    val withdrawalSequence: Long,
    val lastSeenUtc: String,
) {
    fun validate() {
        identity.validate()
        require(Regex("[a-f0-9]{64}").matches(deviceKeySha256) && withdrawalSequence >= 0) { "lease" }
        val issued = PackSchemaValidator.instant(issuedUtc)
        val expires = PackSchemaValidator.instant(expiresUtc)
        val lastSeen = PackSchemaValidator.instant(lastSeenUtc)
        require(expiresUtc == identity.expiresUtc && issued < expires && lastSeen >= issued) { "lease_time" }
    }

    /** Bounded wall-clock model: never below the last instant already observed. */
    fun leaseNow(wallNow: Instant, anchoredNow: Instant? = null): Instant =
        maxOf(wallNow, Instant.parse(lastSeenUtc), anchoredNow ?: Instant.parse(lastSeenUtc))
}

internal enum class PilotLeaseRefusal { EXPIRED, WITHDRAWN, RECONNECT, CLOCK, UNAVAILABLE }

internal object PilotVisitLeasePolicy {
    /**
     * Pure read decision for an already accepted pack. [knownWithdrawn] is the
     * union of pinned, historical and fresh withdrawals known to this device;
     * [revokedInRegistry] is the irreversible local flag. Returns null when the
     * lease authorizes reading, otherwise the differentiated refusal reason.
     */
    fun refusal(
        lease: PilotVisitLease?,
        active: LocalPackIdentity?,
        revokedInRegistry: Boolean,
        knownWithdrawn: Set<String>,
        deviceKeySha256: String?,
        wallNow: Instant,
        anchoredNow: Instant? = null,
    ): PilotLeaseRefusal? {
        if (active == null) return PilotLeaseRefusal.UNAVAILABLE
        if (revokedInRegistry || active.revisionId in knownWithdrawn) return PilotLeaseRefusal.WITHDRAWN
        if (lease == null) return PilotLeaseRefusal.RECONNECT
        val valid = try {
            lease.validate()
            true
        } catch (_: Exception) {
            false
        }
        if (!valid || lease.identity != active) return PilotLeaseRefusal.RECONNECT
        if (deviceKeySha256 == null || deviceKeySha256 != lease.deviceKeySha256) {
            return PilotLeaseRefusal.RECONNECT
        }
        if (wallNow < Instant.parse(lease.issuedUtc)) return PilotLeaseRefusal.CLOCK
        if (lease.leaseNow(wallNow, anchoredNow) >= Instant.parse(lease.expiresUtc)) {
            return PilotLeaseRefusal.EXPIRED
        }
        return null
    }
}
