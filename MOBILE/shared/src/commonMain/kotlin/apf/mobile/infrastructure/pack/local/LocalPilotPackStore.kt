package apf.mobile.infrastructure.pack.local

import apf.mobile.infrastructure.pack.download.PilotPackReadiness

/** All implementations own a private scope, one exclusive reader/writer fence and a
 * persistent anti-rollback registry. No method is an authorization to expose a pack.
 */
internal interface LocalPilotPackStore {
    suspend fun highWater(): Long
    suspend fun activeIdentity(): LocalPackIdentity?
    suspend fun install(evidence: LocalPackEvidence, currentOffer: PilotPackReadiness.Available): LocalPackIdentity
    suspend fun readActive(): LocalPackCatalog?
}
