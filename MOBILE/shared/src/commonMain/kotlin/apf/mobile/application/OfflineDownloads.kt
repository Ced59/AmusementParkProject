package apf.mobile.application

/** User-facing pilot port. No storage paths, signatures, credentials or fixtures.
 * A preview describes signed content; it is not a serving authorization.
 * Production composition does not supply this port.
 */
interface OfflineDownloads {
    val deviceEnrollment: PilotDeviceEnrollment? get() = null
    val parkId: String
    val parkName: String
    suspend fun inspect(): CatalogResult<OfflineDownloadOffer?>
    suspend fun download(offer: OfflineDownloadOffer, allowMetered: Boolean,
                         progress: (OfflineDownloadProgress) -> Unit): CatalogResult<Unit>
    suspend fun installed(): CatalogResult<OfflineInstalledCopy?>
    /** Fresh local-only verification of the exact selected installed copy. */
    suspend fun openInstalled(confirmed: OfflineInstalledCopy): CatalogResult<OfflineParkSummary>
    suspend fun remove(confirmed: OfflineInstalledCopy): CatalogResult<Boolean>
}

data class OfflineDownloadOffer(
    val language: String,
    val transferBytes: Long,
    val requiredFreeBytes: Long,
    val expiresAtUtc: String,
    val credits: List<String>,
)

data class OfflineInstalledCopy(
    val language: String,
    val expiresAtUtc: String,
    val usable: Boolean,
    /** Detached residual files only; never a usable catalogue or valid expiry. */
    val cleanupPending: Boolean = false,
)

/** Point-in-time verified summary; not a persistent visit session or a grant for later reads. */
data class OfflineParkSummary(
    val parkId: String,
    val name: String,
    val language: String,
    val expiresAtUtc: String,
    val zoneCount: Int,
    val itemCount: Int,
)

sealed interface OfflineDownloadProgress {
    data object Checking : OfflineDownloadProgress
    data class Transferring(val verifiedBytes: Long, val totalBytes: Long) : OfflineDownloadProgress
    data object Verifying : OfflineDownloadProgress
    data object Installing : OfflineDownloadProgress
}

/** Local export of a public key only. No transmission, registration or authorization is implied. */
fun interface PilotDeviceEnrollment {
    suspend fun publicKeyForRegistration(): String
}
