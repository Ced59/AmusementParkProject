package apf.mobile.infrastructure.pack.local

import apf.mobile.infrastructure.contract.pack.PackValidationContext
import apf.mobile.infrastructure.pack.download.PilotPackReadiness
import kotlin.time.Instant

/** A short-lived online offer is necessary but never sufficient to activate local bytes.
 * Call only after authenticating the original evidence with current independent trust.
 */
internal object LocalPackInstallPolicy {
    fun isCurrent(offer: PilotPackReadiness.Available, pack: PreparedLocalPack, evidence: LocalPackEvidence,
                  context: PackValidationContext, highWater: Long): Boolean {
        val identity = LocalPackIdentity.from(pack)
        return context.clockTrusted && context.lastAcceptedSequence == highWater &&
            identity.revisionSequence > highWater && identity.revisionId !in context.revokedRevisionIds &&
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
