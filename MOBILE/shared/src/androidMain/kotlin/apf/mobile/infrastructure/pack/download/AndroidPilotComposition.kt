package apf.mobile.infrastructure.pack.download

import android.content.Context
import apf.mobile.application.OfflineDownloads
import apf.mobile.infrastructure.contract.pack.*
import apf.mobile.infrastructure.createPlatformClient
import apf.mobile.infrastructure.pack.local.*
import io.ktor.client.HttpClient

/**
 * Internal composition, not provisioning. The app host must supply an exact
 * independently approved endpoint, registry digest/bytes, withdrawals and
 * authenticated time source. No values are sourced from server discovery,
 * preferences, intents, fixture assets or the public APF API.
 *
 * One handle per app graph, closed with that graph. Construction never calls
 * the network. Even without a currently trusted clock the local management
 * port can inspect/detach bytes, but network discovery and reads fail closed.
 */
internal class AndroidPilotComposition private constructor(
    private val http: HttpClient,
    val downloads: OfflineDownloads,
) {
    fun close() = http.close()

    companion object {
        fun create(
            context: Context,
            configuration: PilotApprovedConfiguration,
            registryBytes: ByteArray,
            trustedNow: () -> PilotTrustedTime?,
        ): AndroidPilotComposition {
            val app = context.applicationContext
            require(app.packageName in setOf("fun.amusementparks.dev", "fun.amusementparks.dev.debug"))
            val parkId = configuration.parkId
            val parkName = configuration.parkName
            val appVersion = configuration.appVersion
            val scope = PackChoiceScope(parkId, "fr", "essential").also { it.validate() }
            val trust = PinnedPilotTrust(configuration.registrySha256, registryBytes, parkId, "fr",
                "android", appVersion, configuration.revokedRevisionIds, trustedNow)
            val client = PilotPackClient("android", appVersion).also { require(it.isValid()) }
            val store = AndroidPilotPackStore(app, scope, trust::trust, trust::policy)
            val staging = AndroidPilotChunkStaging(app, scope)
            val admission = AndroidPilotAdmission(app)
            val http = createPlatformClient()
            return try {
                val repository = OfflinePackPilotRepository(http, configuration.endpoint.baseUrl, client) {
                    trust.policy(0L).now
                }
                val coordinator = PilotPackInstallCoordinator(repository, store, trust::trust,
                    ::AndroidPackSignatureVerifier, trust::policy,
                    LocalPackImportPreparer(AndroidLocalPackGzipDecoder), staging)
                AndroidPilotComposition(http, PilotOfflineDownloads(parkId, parkName,
                    repository, coordinator, store, admission::sample))
            } catch (failure: Throwable) {
                http.close()
                throw failure
            }
        }
    }
}
