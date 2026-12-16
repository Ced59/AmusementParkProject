package apf.mobile.infrastructure.pack.local

import apf.mobile.infrastructure.contract.pack.PackValidationContext
import apf.mobile.infrastructure.pack.download.PilotPackReadiness
import kotlin.time.Instant

/** A short-lived online offer is necessary but never sufficient to activate local bytes.
 * Call only after authenticating the original evidence with current independent trust.
 */
internal object LocalPackInstallPolicy {
    fun isCurrent(offer: PilotPackReadiness.Available, pack: PreparedLocalPack, evidence: LocalPackEvidence,
                  context: PackValidationContext, highWater: Long,
                  retainedHighWater: LocalPackIdentity? = null): Boolean {
        val identity = LocalPackIdentity.from(pack)
        // Anti-rollback refuses lower or revoked revisions, not reinstalling the
        // exact already-accepted revision after removal (identity must match the
        // retained registry row; a substituted identity at equal sequence fails).
        val sequenceAccepted = identity.revisionSequence > highWater ||
            (identity.revisionSequence == highWater && identity == retainedHighWater)
        // Cryptographic validation of an exact reinstall runs with seq-1 (the
        // manifest validator requires a strictly newer sequence); the registry
        // identity equality above is what authorizes the equal sequence.
        val contextBound = context.lastAcceptedSequence == highWater ||
            (identity == retainedHighWater && context.lastAcceptedSequence == highWater - 1)
        return context.clockTrusted && contextBound &&
            sequenceAccepted && identity.revisionId !in context.revokedRevisionIds &&
            context.parkId == identity.parkId && context.locale == identity.locale && context.tier == identity.tier &&
            offer.parkId == identity.parkId && offer.locale == identity.locale &&
            offer.revisionId == identity.revisionId && offer.revisionSequence == identity.revisionSequence &&
            offer.envelopeBytes == evidence.envelopeBytes && offer.transferBytes == evidence.transferBytes &&
            offer.transferBytes == pack.manifest.totalTransferBytes &&
            offer.expiresAt == Instant.parse(pack.manifest.expiresAtUtc) &&
            context.now < offer.availableUntil && offer.availableUntil <= offer.expiresAt &&
            context.now < Instant.parse(identity.expiresUtc)
    }
}
