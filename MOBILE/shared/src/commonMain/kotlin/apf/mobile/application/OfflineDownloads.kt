package apf.mobile.application

/** User-facing pilot port. No storage paths, signatures, credentials or fixtures.
 * A preview describes signed content; it is not a serving authorization.
 * Production composition does not supply this port.
 */
interface OfflineDownloads {
    val parkId: String
    val parkName: String
    suspend fun inspect(): CatalogResult<OfflineDownloadOffer?>
    suspend fun download(offer: OfflineDownloadOffer, allowMetered: Boolean,
                         progress: (OfflineDownloadProgress) -> Unit): CatalogResult<Unit>
    suspend fun installed(): CatalogResult<OfflineInstalledCopy?>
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

sealed interface OfflineDownloadProgress {
    data object Checking : OfflineDownloadProgress
    data class Transferring(val verifiedBytes: Long, val totalBytes: Long) : OfflineDownloadProgress
    data object Verifying : OfflineDownloadProgress
    data object Installing : OfflineDownloadProgress
}
