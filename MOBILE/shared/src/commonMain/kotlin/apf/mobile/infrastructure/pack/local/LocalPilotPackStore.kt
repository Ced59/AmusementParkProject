package apf.mobile.infrastructure.pack.local

import apf.mobile.infrastructure.pack.download.PilotPackReadiness

internal const val PILOT_LOCAL_RESERVE_BYTES = 8L * 1024 * 1024

/** All implementations own a private scope, one exclusive reader/writer fence and a
 * persistent anti-rollback registry. No method is an authorization to expose a pack.
 */
internal interface LocalPilotPackStore {
    suspend fun highWater(): Long
    suspend fun activeIdentity(): LocalPackIdentity?
    /** Exact non-revoked retained high-water identity, for reinstall after removal. */
    suspend fun retainedHighWater(): LocalPackIdentity? = null
    suspend fun install(evidence: LocalPackEvidence, currentOffer: PilotPackReadiness.Available): LocalPackIdentity
    suspend fun readActive(): LocalPackCatalog?
}

// Separate management contract so download-only callers cannot detach a pack.
// A snapshot is registry metadata, not permission to read an expired pack.
internal interface ManagedLocalPilotPackStore : LocalPilotPackStore {
    suspend fun removalSnapshot(): LocalPackActivationState
    suspend fun managementSnapshot(): PilotPackManagementSnapshot
    suspend fun readActiveFor(expected: LocalPackActivationState): LocalPackCatalog?
    /** Differentiated lease refusal for the installed copy, null when readable. */
    suspend fun leaseRefusal(): PilotLeaseRefusal? = PilotLeaseRefusal.UNAVAILABLE
    suspend fun remove(confirmed: LocalPackActivationState): PilotPackRemovalResult
}

/** Read atomically under the same scope fence; detached bytes do not imply an installed copy. */
internal data class PilotPackManagementSnapshot(
    val state: LocalPackActivationState,
    val cleanupPending: Boolean,
)

internal data class PilotPackRemovalResult(
    val decision: PackRemovalDecision,
    // A committed detach is never reported as a failed detach because cleanup failed.
    val cleanupPending: Boolean = false,
)
