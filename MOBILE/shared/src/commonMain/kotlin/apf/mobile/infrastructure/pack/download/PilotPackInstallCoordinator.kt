package apf.mobile.infrastructure.pack.download

import apf.mobile.application.CatalogResult
import apf.mobile.infrastructure.contract.pack.*
import apf.mobile.infrastructure.pack.local.*
import kotlinx.coroutines.CancellationException

/**
 * Explicit caller-initiated installation of one Essential scope. Discovery, signature
 * verification and a second exact online readiness request precede the durable commit.
 * The storage adapter independently revalidates evidence and high-water under its fence.
 * No background retry, implicit permission, fixture fallback or UI-side file access.
 */
internal data class PilotPackAdmission(
    val network: PackNetwork,
    val allowMetered: Boolean,
    val freeBytes: Long?,
)

internal class PilotPackInstallCoordinator(
    private val repository: OfflinePackPilotRepository,
    private val store: LocalPilotPackStore,
    private val trust: () -> PackTrustSnapshot,
    private val verifierFactory: (Map<String, ByteArray>) -> PackSignatureVerifier,
    private val policy: (Long) -> PackValidationContext,
    private val preparer: LocalPackImportPreparer,
    private val staging: PilotChunkStaging? = null,
) {
    suspend fun preview(offer: PilotPackReadiness.Available): CatalogResult<PilotPackPreview> =
        try {
            val highWater = store.highWater()
            val retained = store.retainedHighWater()
            val validationHighWater = if (offer.revisionSequence == highWater && highWater > 0 &&
                retained?.revisionId == offer.revisionId && store.activeIdentity() == null) {
                highWater - 1
            } else {
                highWater
            }
            repository.inspectVerifiedOffer(offer, trust, verifierFactory) { policy(validationHighWater) }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            CatalogResult.InvalidResponse
        }

    suspend fun install(preview: PilotPackPreview, progress: (PilotPackProgress) -> Unit = {},
                        admission: () -> PilotPackAdmission): CatalogResult<LocalPackIdentity> {
        val confirmed = preview.offer
        fun canTransfer(choice: PackChoiceOffer): Boolean {
            val current = admission()
            return LocalPackManagementPolicy.choice(
                PackChoiceScope(confirmed.parkId, confirmed.locale, "essential"), choice,
                current.network, current.allowMetered, current.freeBytes, PILOT_LOCAL_RESERVE_BYTES,
            ) == PackChoiceDecision.READY
        }
        return try {
            progress(PilotPackProgress.Checking)
            val parkId = confirmed.parkId
            val locale = confirmed.locale
            val highWater = store.highWater()
            val initial = policy(highWater)
            if (!initial.clockTrusted || initial.parkId != parkId || initial.locale != locale ||
                initial.tier != "essential" || initial.lastAcceptedSequence != highWater ||
                confirmed.revisionId in initial.revokedRevisionIds || initial.now >= confirmed.expiresAt ||
                confirmed.availableUntil > confirmed.expiresAt) return CatalogResult.InvalidResponse
            val offer = when (val r = repository.readiness(parkId, locale)) {
                is CatalogResult.Data -> r.value as? PilotPackReadiness.Available ?: return CatalogResult.InvalidResponse
                is CatalogResult.HttpError -> return r
                CatalogResult.NetworkError -> return CatalogResult.NetworkError
                CatalogResult.InvalidResponse -> return CatalogResult.InvalidResponse
                CatalogResult.Unconfigured -> return CatalogResult.Unconfigured
                is CatalogResult.Restricted -> return r
            }
            // Consent describes immutable signed content, not a short-lived serving lease.
            // Even if the displayed lease expired while the visitor was reading, the
            // freshly fetched offer and manifest must authorize the actual transfer.
            // A fresh offer may renew its short availability deadline, but must not
            // change what the visitor confirmed (scope, revision, size or expiry).
            if (!sameConfirmedPack(confirmed, offer)) return CatalogResult.InvalidResponse
            val retained = store.retainedHighWater()
            val exactReinstall = offer.revisionSequence == highWater && highWater > 0 &&
                retained?.revisionId == offer.revisionId && retained.payloadSha256 == preview.payloadSha256 &&
                store.activeIdentity() == null
            val validationHighWater = if (exactReinstall) highWater - 1 else highWater
            if (offer.revisionSequence <= highWater && !exactReinstall) {
                // Commit and coroutine cancellation can race after the durable boundary.
                // Reconcile an exact, freshly verified active identity, not a replayed import.
                val active = store.activeIdentity()
                return if (active != null && active.parkId == parkId && active.locale == locale &&
                    active.revisionSequence == offer.revisionSequence && active.revisionId == offer.revisionId &&
                    active.revisionSequence == highWater && active.payloadSha256 == preview.payloadSha256) CatalogResult.Data(active)
                else CatalogResult.InvalidResponse
            }
            if (!canTransfer(preview.choice)) return CatalogResult.InvalidResponse
            val download = when (val r = repository.downloadVerified(offer, trust, verifierFactory,
                { policy(validationHighWater) }, preparer, staging, preview, ::canTransfer, progress)) {
                is CatalogResult.Data -> r.value
                is CatalogResult.HttpError -> return r
                CatalogResult.NetworkError -> return CatalogResult.NetworkError
                CatalogResult.InvalidResponse -> return CatalogResult.InvalidResponse
                CatalogResult.Unconfigured -> return CatalogResult.Unconfigured
                is CatalogResult.Restricted -> return r
            }
            // Freshness of a discovery response is short, not a long-lived grant.
            val current = when (val r = repository.readiness(parkId, locale)) {
                is CatalogResult.Data -> r.value as? PilotPackReadiness.Available ?: return CatalogResult.InvalidResponse
                is CatalogResult.HttpError -> return r
                CatalogResult.NetworkError -> return CatalogResult.NetworkError
                CatalogResult.InvalidResponse -> return CatalogResult.InvalidResponse
                CatalogResult.Unconfigured -> return CatalogResult.Unconfigured
                is CatalogResult.Restricted -> return r
            }
            if (!sameConfirmedPack(confirmed, current)) return CatalogResult.InvalidResponse
            if (!LocalPackInstallPolicy.isCurrent(current, download.prepared, download.evidence,
                policy(validationHighWater), highWater, retained)) return CatalogResult.InvalidResponse
            if (!canTransfer(preview.choice)) return CatalogResult.InvalidResponse
            progress(PilotPackProgress.Installing)
            CatalogResult.Data(store.install(download.evidence, current))
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            CatalogResult.InvalidResponse
        }
    }

    private fun sameConfirmedPack(confirmed: PilotPackReadiness.Available,
                                  current: PilotPackReadiness.Available): Boolean =
        current.copy(availableUntil = confirmed.availableUntil) == confirmed
}
