package apf.mobile.infrastructure.pack.download

import android.content.Context
import apf.mobile.application.OfflineDownloads
import apf.mobile.infrastructure.contract.pack.*
import apf.mobile.infrastructure.createPlatformClient
import apf.mobile.infrastructure.pack.local.*
import io.ktor.client.HttpClient
import java.security.SecureRandom

/** One Dev graph with distinct UTC and pack clients. No network at construction. */
internal class AndroidPilotComposition private constructor(
    private val http: HttpClient,
    private val clockHttp: HttpClient,
    private val clock: PilotUtcSession,
    val downloads: OfflineDownloads,
) {
    fun close() {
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
                    store = AndroidPilotUtcReceiptStore(app, approved.receiptBinding), exchange = timeTransport::exchange)
                val trust = PinnedPilotTrust(configuration.registrySha256, approved.registry, parkId, "fr",
                    "android", appVersion, configuration.revokedRevisionIds, clock::now)
                authority.requireIndependentOf(trust.trust())
                val client = PilotPackClient("android", appVersion).also { require(it.isValid()) }
                val store = AndroidPilotPackStore(app, scope, trust::trust, trust::policy)
                val staging = AndroidPilotChunkStaging(app, scope)
                val admission = AndroidPilotAdmission(app)
                val http = createPlatformClient()
                try {
                    val repository = OfflinePackPilotRepository(http, configuration.endpoint.baseUrl, client) {
                        trust.policy(0L).now
                    }
                    val coordinator = PilotPackInstallCoordinator(repository, store, trust::trust,
                        ::AndroidPackSignatureVerifier, trust::policy,
                        LocalPackImportPreparer(AndroidLocalPackGzipDecoder), staging)
                    return AndroidPilotComposition(http, clockHttp, clock, PilotOfflineDownloads(parkId, parkName,
                        repository, coordinator, store, admission::sample, clock::refresh, clock::restore))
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
