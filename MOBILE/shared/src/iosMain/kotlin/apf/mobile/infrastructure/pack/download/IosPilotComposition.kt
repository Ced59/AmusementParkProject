package apf.mobile.infrastructure.pack.download

import apf.mobile.application.OfflineDownloads
import apf.mobile.infrastructure.contract.pack.*
import apf.mobile.infrastructure.createPlatformClient
import apf.mobile.infrastructure.pack.local.*
import io.ktor.client.HttpClient
import platform.Foundation.NSBundle

/** iOS counterpart of the Android composition. The independently approved
 * configuration and authenticated clock must be provided by the Dev host.
 * No defaults, server discovery, wall-clock fallback or public API endpoint.
 */
internal class IosPilotComposition private constructor(
    private val http: HttpClient,
    private val admission: IosPilotAdmission,
    val downloads: OfflineDownloads,
) {
    fun close() {
        try { admission.close() } finally { http.close() }
    }

    companion object {
        fun create(
            approvedEndpoint: PilotApprovedEndpoint,
            parkId: String,
            parkName: String,
            appVersion: String,
            approvedRegistrySha256: String,
            registryBytes: ByteArray,
            revokedRevisionIds: Set<String>,
            trustedNow: () -> PilotTrustedTime?,
        ): IosPilotComposition {
            require(NSBundle.mainBundle.bundleIdentifier == "fun.amusementparks.dev")
            val scope = PackChoiceScope(parkId, "fr", "essential").also { it.validate() }
            val trust = PinnedPilotTrust(approvedRegistrySha256, registryBytes, parkId, "fr",
                "ios", appVersion, revokedRevisionIds, trustedNow)
            val client = PilotPackClient("ios", appVersion).also { require(it.isValid()) }
            val store = IosPilotPackStore(scope, trust::trust, trust::policy)
            val staging = IosPilotChunkStaging(scope)
            val http = createPlatformClient()
            try {
                val admission = IosPilotAdmission(IosPilotPrivateFile.devBase())
                try {
                    val repository = OfflinePackPilotRepository(http, approvedEndpoint.baseUrl, client) {
                        trust.policy(0L).now
                    }
                    val coordinator = PilotPackInstallCoordinator(repository, store, trust::trust,
                        ::IosPackSignatureVerifier, trust::policy,
                        LocalPackImportPreparer(IosLocalPackGzipDecoder), staging)
                    return IosPilotComposition(http, admission, PilotOfflineDownloads(parkId, parkName,
                        repository, coordinator, store, admission::sample))
                } catch (failure: Throwable) {
                    admission.close()
                    throw failure
                }
            } catch (failure: Throwable) {
                http.close()
                throw failure
            }
        }
    }
}
