package apf.mobile.application

/** User-facing pilot port. No storage paths, signatures, credentials or fixtures.
 * A preview describes signed content; it is not a serving authorization.
 * Production composition does not supply this port.
 */
interface OfflineDownloads {
    val deviceEnrollment: PilotDeviceEnrollment? get() = null
    /** Local visit sessions (IMP-027), pilot composition only; the session
     * target is bound to this port's verified park. Null elsewhere. */
    val visitSessions: VisitSessions? get() = null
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
    /** Differentiated refusal when not usable; never a generic dead end. */
    val refusal: OfflineInstalledRefusal? = null,
)

enum class OfflineInstalledRefusal { EXPIRED, WITHDRAWN, RECONNECT, CLOCK, UNAVAILABLE }

/** Verified local catalogue under a fresh proof or a valid visit lease;
 * never presented as up to date. Content comes only from the signed pack:
 * unknown values stay unknown, no external photo or request per row. */
data class OfflineParkSummary(
    val parkId: String,
    val name: String,
    val language: String,
    val expiresAtUtc: String,
    val zoneCount: Int,
    val itemCount: Int,
    val zones: List<String> = emptyList(),
    val items: List<OfflineLocalItem> = emptyList(),
    /** Signed item points from the verified pack (APF coordinates only). */
    val points: List<OfflineLocalPoint> = emptyList(),
)

/** One signed point of an item. [kind] is the pack point kind ("position",
 * "entrance", ...); coordinates are decimal degrees from the pack, never
 * invented or fetched. Items without a point simply have none here. */
data class OfflineLocalPoint(
    val itemId: String,
    val kind: String,
    val latitude: Double,
    val longitude: Double,
)

/** One local sheet entry. [zoneName] is null when the pack has no zone for
 * it; [hasPosition] only says a signed point exists, never invents one. */
data class OfflineLocalItem(
    val id: String,
    val name: String,
    val zoneName: String?,
    val category: String,
    val type: String,
    val hasPosition: Boolean,
)

sealed interface OfflineDownloadProgress {
    data object Checking : OfflineDownloadProgress
    data class Transferring(val verifiedBytes: Long, val totalBytes: Long) : OfflineDownloadProgress
    data object Verifying : OfflineDownloadProgress
    data object Installing : OfflineDownloadProgress
}

/**
 * Explicit, user-triggered first-install enrolment. This is the only path
 * allowed to initialize the local withdrawal history of a new installation;
 * refresh/restore/open must never reset a missing historical state. Returns
 * the public key to register when the platform has a device key, or null
 * when enrolment only initializes the local history. No transmission,
 * registration or authorization is implied; failure is closed.
 */
interface PilotDeviceEnrollment {
    suspend fun enrollFirstInstallation(): String?
}
