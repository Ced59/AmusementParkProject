package apf.mobile.infrastructure.pack.download

import android.content.Context
import apf.mobile.application.OfflineDownloads
import apf.mobile.infrastructure.contract.pack.*
import apf.mobile.infrastructure.createPlatformClient
import apf.mobile.infrastructure.pack.local.*
import apf.mobile.application.VisitSessionFeature
import apf.mobile.application.VisitSessions
import apf.mobile.infrastructure.visit.AndroidVisitSessions
import apf.mobile.infrastructure.visit.SqliteVisitSessions
import io.ktor.client.HttpClient
import java.security.SecureRandom

/** One Dev graph with distinct UTC and pack clients. No network at construction. */
internal class AndroidPilotComposition private constructor(
    private val http: HttpClient,
    private val clockHttp: HttpClient,
    private val clock: PilotUtcSession,
    private val withdrawals: PilotWithdrawalSession,
    private val visitSessions: VisitSessions?,
    val downloads: OfflineDownloads,
) {
    fun close() {
        // IMP-032: only the SQLite port owns a connection to close;
        // a blocked port holds nothing.
        (visitSessions as? SqliteVisitSessions)?.close()
        withdrawals.close()
        clock.close()
        try { clockHttp.close() } finally { http.close() }
    }

    companion object {
        fun create(context: Context, approved: DevPilotProvisioning.Approved): AndroidPilotComposition {
            val app = context.applicationContext
            require(app.packageName in setOf("fun.amusementparks.dev", "fun.amusementparks.dev.debug"))
            val configuration = approved.configuration
            val authority = approved.utcAuthority
            val parkId = configuration.parkId
            val parkName = configuration.parkName
            val appVersion = configuration.appVersion
            val scope = PackChoiceScope(parkId, "fr", "essential").also { it.validate() }
            val clockHttp = createPlatformClient()
            try {
                val timeTransport = PilotUtcHttpTransport(clockHttp, authority)
                val source = AndroidPilotMonotonicSource(app)
                val random = SecureRandom()
                val clock = PilotUtcSession(authority.keyId, AndroidPackSignatureVerifier(authority.verifierKeys()),
                    86_400_000L, { ByteArray(32).also(random::nextBytes) }, source::sample,
                    store = AndroidPilotUtcReceiptStore(app, approved.receiptBinding,
                        listOfNotNull(approved.legacyReceiptBinding)), exchange = timeTransport::exchange)
                val pinned = PinnedPilotTrust(configuration.registrySha256, approved.registry, parkId, "fr",
                    "android", appVersion, configuration.revokedRevisionIds, clock::now)
                authority.requireIndependentOf(pinned.trust())
                val withdrawalAuthority = approved.withdrawalAuthority
                require(withdrawalAuthority.parkId == parkId)
                withdrawalAuthority.requireIndependentOf(pinned.trust())
                val receipts = AndroidPilotWithdrawalReceiptStore(app, parkId,
                    withdrawalAuthority.keyId, withdrawalAuthority.pin,
                    approved.legacyWithdrawalAuthorityPins)
                val transport = PilotWithdrawalHttpTransport(clockHttp, withdrawalAuthority)
                val withdrawals = PilotWithdrawalSession(parkId, withdrawalAuthority.keyId,
                    AndroidPackSignatureVerifier(withdrawalAuthority.verifierKeys()), receipts,
                    { ByteArray(32).also(random::nextBytes) }, source::sample, clock::now, transport::exchange)
                val trust = PilotWithdrawalTrust(pinned, withdrawals)
                val client = PilotPackClient("android", appVersion).also { require(it.isValid()) }
                val store = AndroidPilotPackStore(app, scope, trust::trust, trust::policy,
                        trust::leasePolicy, trust::leaseIssuance, AndroidPilotDeviceKey::existingFingerprintSha256,
                        // Authenticated UTC anchor, independent of withdrawal-proof
                        // freshness, for the lease expiry check.
                        anchoredNow = clock::now)
                val staging = AndroidPilotChunkStaging(app, scope)
                val admission = AndroidPilotAdmission(app)
                val http = createPlatformClient()
                try {
                    http.installPilotDeviceProof(configuration.endpoint.baseUrl, parkId, client, AndroidPilotDeviceKey::sign)
                    val repository = OfflinePackPilotRepository(http, configuration.endpoint.baseUrl, client) {
                        trust.policy(0L).now
                    }
                    val coordinator = PilotPackInstallCoordinator(repository, store, trust::trust,
                        ::AndroidPackSignatureVerifier, trust::policy,
                        LocalPackImportPreparer(AndroidLocalPackGzipDecoder), staging)
                    // Explicit enrolment is the only first-install history
                    // initialization path; it precedes device-key creation.
                    val enrollment = PilotEnrollment(pilotFirstInstallEnrollment(
                        receipts::readAuthenticated, receipts::initializeNewInstallation, store,
                    ) { withdrawals.knownSnapshot() != null }, AndroidPilotDeviceKey::publicKeyForRegistration)
                    val visits = if (VisitSessionFeature.ENABLED_FOR_PILOT_DEV)
                        AndroidVisitSessions.create(app, parkId) else null
                    return AndroidPilotComposition(http, clockHttp, clock, withdrawals, visits, PilotOfflineDownloads(parkId, parkName,
                        repository, coordinator, store, admission::sample,
                        deviceEnrollment = enrollment, visitSessions = visits,
                        refreshTrustedTime = { clock.refresh() && withdrawals.refresh() },
                        // Local restore only: same-boot UTC anchor first, then
                        // known restrictions; never a freshness requirement or
                        // a network request for opening an accepted pack (lease).
                        restoreTrustedTime = { restorePilotLocalTrust(clock, withdrawals) },
                        stagingPending = { staging.hasStaged() }, clearStaging = { staging.clearStaged() }))
                } catch (failure: Throwable) {
                    http.close()
                    throw failure
                }
            } catch (failure: Throwable) {
                clockHttp.close()
                throw failure
            }
        }
    }
}
