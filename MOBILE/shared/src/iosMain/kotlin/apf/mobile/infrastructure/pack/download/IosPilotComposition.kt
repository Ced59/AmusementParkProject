package apf.mobile.infrastructure.pack.download

import apf.mobile.application.OfflineDownloads
import apf.mobile.infrastructure.contract.pack.*
import apf.mobile.infrastructure.createPlatformClient
import apf.mobile.infrastructure.pack.local.*
import apf.mobile.application.VisitSessionFeature
import apf.mobile.application.VisitSessions
import apf.mobile.infrastructure.visit.IosVisitSessions
import apf.mobile.infrastructure.visit.SqliteVisitSessions
import io.ktor.client.HttpClient
import kotlinx.cinterop.*
import platform.Foundation.NSBundle
import platform.Security.SecRandomCopyBytes
import platform.Security.kSecRandomDefault

/** One Dev graph with distinct UTC and pack clients. No network at construction. */
internal class IosPilotComposition private constructor(
    private val http: HttpClient,
    private val clockHttp: HttpClient,
    private val clock: PilotUtcSession,
    private val withdrawals: PilotWithdrawalSession,
    private val admission: IosPilotAdmission,
    private val visitSessions: VisitSessions?,
    val downloads: OfflineDownloads,
) {
    fun close() {
        // IMP-032: only the SQLite port owns a connection to close;
        // a blocked port holds nothing.
        (visitSessions as? SqliteVisitSessions)?.close()
        withdrawals.close()
        clock.close()
        try { admission.close() } finally {
            try { clockHttp.close() } finally { http.close() }
        }
    }

    companion object {
        fun create(approved: DevPilotProvisioning.Approved): IosPilotComposition {
            require(NSBundle.mainBundle.bundleIdentifier == "fun.amusementparks.dev")
            val configuration = approved.configuration
            val authority = approved.utcAuthority
            val parkId = configuration.parkId
            val parkName = configuration.parkName
            val appVersion = configuration.appVersion
            val scope = PackChoiceScope(parkId, "fr", "essential").also { it.validate() }
            val clockHttp = createPlatformClient()
            try {
                val timeTransport = PilotUtcHttpTransport(clockHttp, authority)
                val source = IosPilotMonotonicSource()
                val clock = PilotUtcSession(authority.keyId, IosPackSignatureVerifier(authority.verifierKeys()),
                    86_400_000L, ::nonce, source::sample, exchange = timeTransport::exchange)
                val pinned = PinnedPilotTrust(configuration.registrySha256, approved.registry, parkId, "fr",
                    "ios", appVersion, configuration.revokedRevisionIds, clock::now)
                authority.requireIndependentOf(pinned.trust())
                val withdrawalAuthority = approved.withdrawalAuthority
                require(withdrawalAuthority.parkId == parkId)
                withdrawalAuthority.requireIndependentOf(pinned.trust())
                val receipts = IosPilotWithdrawalReceiptStore(parkId,
                    withdrawalAuthority.keyId, withdrawalAuthority.pin,
                    approved.legacyWithdrawalAuthorityPins)
                val transport = PilotWithdrawalHttpTransport(clockHttp, withdrawalAuthority)
                val withdrawals = PilotWithdrawalSession(parkId, withdrawalAuthority.keyId,
                    IosPackSignatureVerifier(withdrawalAuthority.verifierKeys()), receipts,
                    ::nonce, source::sample, clock::now, transport::exchange)
                val trust = PilotWithdrawalTrust(pinned, withdrawals)
                val client = PilotPackClient("ios", appVersion).also { require(it.isValid()) }
                val store = IosPilotPackStore(scope, trust::trust, trust::policy, trust::leasePolicy, trust::leaseIssuance,
                    // Authenticated UTC anchor, independent of withdrawal-proof
                    // freshness, for the lease expiry check.
                    anchoredNow = clock::now)
                val staging = IosPilotChunkStaging(scope)
                val http = createPlatformClient()
                try {
                    val admission = IosPilotAdmission(IosPilotPrivateFile.devBase())
                    try {
                        val repository = OfflinePackPilotRepository(http, configuration.endpoint.baseUrl, client) {
                            trust.policy(0L).now
                        }
                        val coordinator = PilotPackInstallCoordinator(repository, store, trust::trust,
                            ::IosPackSignatureVerifier, trust::policy,
                            LocalPackImportPreparer(IosLocalPackGzipDecoder), staging)
                        // Explicit enrolment is the only first-install history
                        // initialization path; iOS has no device key yet.
                        val enrollment = PilotEnrollment(pilotFirstInstallEnrollment(
                            receipts::readAuthenticated, receipts::initializeNewInstallation, store,
                        ) { withdrawals.knownSnapshot() != null })
                        val visits = if (VisitSessionFeature.ENABLED_FOR_PILOT_DEV)
                            IosVisitSessions.create(parkId) else null
                        return IosPilotComposition(http, clockHttp, clock, withdrawals, admission, visits,
                            PilotOfflineDownloads(parkId, parkName, repository, coordinator, store, admission::sample,
                                deviceEnrollment = enrollment, visitSessions = visits,
                                refreshTrustedTime = { clock.refresh() && withdrawals.refresh() },
                                // Local restore only; lease path needs no freshness.
                                // iOS persists no UTC receipt, so the anchor restore
                                // is a no-op and never refuses the lease by itself.
                                restoreTrustedTime = { restorePilotLocalTrust(clock, withdrawals) },
                                stagingPending = { staging.hasStaged() }, clearStaging = { staging.clearStaged() }))
                    } catch (failure: Throwable) {
                        admission.close()
                        throw failure
                    }
                } catch (failure: Throwable) {
                    http.close()
                    throw failure
                }
            } catch (failure: Throwable) {
                clockHttp.close()
                throw failure
            }
        }

        @OptIn(ExperimentalForeignApi::class)
        private fun nonce(): ByteArray = ByteArray(32).also { bytes ->
            val status = bytes.usePinned { SecRandomCopyBytes(kSecRandomDefault, bytes.size.convert(), it.addressOf(0)) }
            check(status == 0) { "pilot_utc_nonce" }
        }
    }
}
