package apf.mobile.infrastructure.pack.download

import apf.mobile.application.*
import apf.mobile.infrastructure.pack.local.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.sync.Mutex

/** Single authorized pilot scope, one explicit operation at a time.
 * UI values are never reconstructed into an authorization; we keep the exact
 * verified preview and removal snapshot privately until the next action.
 */
internal class PilotOfflineDownloads(
    override val parkId: String,
    override val parkName: String,
    private val repository: OfflinePackPilotRepository,
    private val coordinator: PilotPackInstallCoordinator,
    private val store: ManagedLocalPilotPackStore,
    private val admission: (Boolean) -> PilotPackAdmission,
    private val refreshTrustedTime: suspend () -> Boolean,
    override val deviceEnrollment: PilotDeviceEnrollment? = null,
    override val visitSessions: VisitSessions? = null,
    // Local restore before inspection/opening: authenticated UTC anchor
    // (best-effort, its absence never refuses the lease) then withdrawal-
    // history recheck; required wiring, no permissive default. False means
    // the history is unproven (missing, corrupt, locked or contended) and
    // the copy must stay unusable.
    private val restoreTrustedTime: suspend () -> Boolean,
    // Staging holds a full compressed copy after install; removal must
    // clear it too, and a leftover stays visible as cleanup pending.
    private val stagingPending: suspend () -> Boolean,
    private val clearStaging: suspend () -> Boolean,
) : OfflineDownloads {
    private val operations = Mutex()
    private var consent: Pair<OfflineDownloadOffer, PilotPackPreview>? = null
    private var removal: Pair<OfflineInstalledCopy, LocalPackActivationState>? = null

    init {
        PackChoiceScope(parkId, "fr", "essential").validate()
        require(parkName.isNotBlank() && parkName.length <= 160)
    }

    override suspend fun inspect(): CatalogResult<OfflineDownloadOffer?> = exclusive {
        consent = null
        if (!refreshTrustedTime()) return@exclusive CatalogResult.InvalidResponse
        when (val ready = repository.readiness(parkId, "fr")) {
            is CatalogResult.Data -> {
                val offer = ready.value as? PilotPackReadiness.Available
                    ?: return@exclusive CatalogResult.Data(null)
                // An already installed exact revision does not need another download.
                val active = store.activeIdentity()
                if (active != null && active.revisionSequence == offer.revisionSequence &&
                    active.revisionId == offer.revisionId) return@exclusive CatalogResult.Data(null)
                when (val verified = coordinator.preview(offer)) {
                    is CatalogResult.Data -> {
                        val preview = verified.value
                        val display = OfflineDownloadOffer("fr",
                            preview.choice.transferBytes + preview.offer.envelopeBytes,
                            preview.choice.requiredFreeBytes + PILOT_LOCAL_RESERVE_BYTES,
                            preview.offer.expiresAt.toString(), preview.attributions.toList())
                        consent = display to preview
                        CatalogResult.Data(display)
                    }
                    else -> failure(verified)
                }
            }
            else -> failure(ready)
        }
    }

    override suspend fun download(offer: OfflineDownloadOffer, allowMetered: Boolean,
                                  progress: (OfflineDownloadProgress) -> Unit): CatalogResult<Unit> = exclusive {
        val accepted = consent
        consent = null
        removal = null
        if (accepted == null || accepted.first !== offer) return@exclusive CatalogResult.InvalidResponse
        if (!refreshTrustedTime()) return@exclusive CatalogResult.InvalidResponse
        when (val result = coordinator.install(accepted.second, { state ->
            progress(when (state) {
                PilotPackProgress.Checking -> OfflineDownloadProgress.Checking
                is PilotPackProgress.Transferring -> OfflineDownloadProgress.Transferring(state.verifiedBytes, state.totalBytes)
                PilotPackProgress.Verifying -> OfflineDownloadProgress.Verifying
                PilotPackProgress.Installing -> OfflineDownloadProgress.Installing
            })
        }) { admission(allowMetered).copy(allowMetered = allowMetered) }) {
            is CatalogResult.Data -> CatalogResult.Data(Unit)
            else -> failure(result)
        }
    }

    override suspend fun installed(): CatalogResult<OfflineInstalledCopy?> = exclusive {
        removal = null
        // Local-only restore. Failure must not block inspection or removal of
        // unusable bytes, but the copy is unusable until an authenticated
        // withdrawal history is proven: never fall back to empty withdrawals.
        val historyRestored = restoreTrustedTime()
        val management = store.managementSnapshot()
        val snapshot = management.state
        val identity = snapshot.active ?: snapshot.previous
        val display = if (identity == null) {
            if (!management.cleanupPending && !stagingPending()) return@exclusive CatalogResult.Data(null)
            OfflineInstalledCopy("fr", "", false, cleanupPending = true)
        } else {
            val active = store.activeIdentity()
            val usable = historyRestored && active == identity
            val leaseRefusal = if (usable) null else store.leaseRefusal()
            OfflineInstalledCopy(identity.locale, identity.expiresUtc, usable,
                refusal = if (usable) null else when (leaseRefusal) {
                    // Known permanent restrictions stay the specific reason;
                    // an unproven history otherwise requires reconnection.
                    PilotLeaseRefusal.EXPIRED -> OfflineInstalledRefusal.EXPIRED
                    PilotLeaseRefusal.WITHDRAWN -> OfflineInstalledRefusal.WITHDRAWN
                    PilotLeaseRefusal.CLOCK -> if (historyRestored) OfflineInstalledRefusal.CLOCK
                        else OfflineInstalledRefusal.RECONNECT
                    PilotLeaseRefusal.RECONNECT -> OfflineInstalledRefusal.RECONNECT
                    else -> if (historyRestored) OfflineInstalledRefusal.UNAVAILABLE
                        else OfflineInstalledRefusal.RECONNECT
                })
        }
        // Check the registry and pending state again; never bind changed state.
        if (store.managementSnapshot() != management) return@exclusive CatalogResult.InvalidResponse
        removal = display to snapshot
        CatalogResult.Data(display)
    }

    override suspend fun openInstalled(confirmed: OfflineInstalledCopy): CatalogResult<OfflineParkSummary> = exclusive {
        val accepted = removal
        // A new local inspection is required for subsequent open/removal actions.
        removal = null
        if (accepted == null || accepted.first !== confirmed || !confirmed.usable ||
            confirmed.cleanupPending) return@exclusive CatalogResult.InvalidResponse
        val identity = accepted.second.active ?: return@exclusive CatalogResult.InvalidResponse
        // Recheck local proof after the UI delay. An unproven withdrawal
        // history refuses opening, even for a copy inspected as usable; the
        // store also enforces the current policy before disclosing content.
        if (!restoreTrustedTime()) return@exclusive CatalogResult.InvalidResponse
        val catalogue = store.readActiveFor(accepted.second) ?: return@exclusive CatalogResult.InvalidResponse
        if (catalogue.parkId != parkId || identity.parkId != parkId) return@exclusive CatalogResult.InvalidResponse
        val zoneNames = catalogue.zones.associate { it.id to it.name }
        val positioned = catalogue.points.filter { it.entityKind == "item" }.map { it.entityId }.toSet()
        CatalogResult.Data(OfflineParkSummary(catalogue.parkId, catalogue.name,
            identity.locale, identity.expiresUtc, catalogue.zones.size, catalogue.items.size,
            zones = catalogue.zones.sortedBy { it.sortOrder }.map { it.name },
            items = catalogue.items.map { item ->
                OfflineLocalItem(item.id, item.name, item.zoneId?.let(zoneNames::get),
                    item.category, item.type, item.id in positioned)
            },
            points = catalogue.points.filter { it.entityKind == "item" }.map { point ->
                OfflineLocalPoint(point.entityId, point.kind,
                    point.latitudeE6 / 1_000_000.0, point.longitudeE6 / 1_000_000.0)
            }))
    }

    override suspend fun remove(confirmed: OfflineInstalledCopy): CatalogResult<Boolean> = exclusive {
        val accepted = removal
        removal = null
        consent = null
        if (accepted == null || accepted.first !== confirmed) return@exclusive CatalogResult.InvalidResponse
        val result = store.remove(accepted.second)
        val expected = if (confirmed.cleanupPending) PackRemovalDecision.NOTHING_INSTALLED else PackRemovalDecision.READY
        if (result.decision != expected) return@exclusive CatalogResult.InvalidResponse
        // Staging cleanup is part of removal; failure is reported as
        // cleanup pending so the exact retry path stays available.
        CatalogResult.Data(result.cleanupPending || !clearStaging())
    }

    private suspend fun <T> exclusive(action: suspend () -> CatalogResult<T>): CatalogResult<T> {
        if (!operations.tryLock()) return CatalogResult.InvalidResponse
        return try { action() }
        catch (cancelled: CancellationException) { throw cancelled }
        catch (_: Exception) { CatalogResult.InvalidResponse }
        finally { operations.unlock() }
    }

    private fun failure(result: CatalogResult<*>): CatalogResult<Nothing> = when (result) {
        is CatalogResult.HttpError -> result
        is CatalogResult.Restricted -> result
        CatalogResult.NetworkError -> CatalogResult.NetworkError
        CatalogResult.Unconfigured -> CatalogResult.Unconfigured
        CatalogResult.InvalidResponse -> CatalogResult.InvalidResponse
        is CatalogResult.Data -> error("pilot_unexpected_data")
    }
}
