package apf.mobile.application

import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlin.time.TimeSource

internal data class PublicMobileFlag(val key: String, val isEnabled: Boolean)

internal data class MobileCapabilities(
    val contractVersion: Int,
    val minimumAppVersion: String,
    val minimumPackSchema: Int,
    val maximumPackSchema: Int,
    val maintenance: Boolean,
    val catalogEnabled: Boolean,
    val ttlSeconds: Int,
    val flags: List<PublicMobileFlag>,
) {
    fun validated(): MobileCapabilities {
        require(contractVersion == 1)
        require(parseVersion(minimumAppVersion) != null)
        require(minimumPackSchema in 1..100000 && maximumPackSchema in minimumPackSchema..100000)
        require(ttlSeconds in 1..600)
        require(flags.size <= 64 && flags.all { it.key.matches(Regex("[a-zA-Z0-9._-]{1,100}")) })
        require(flags.map { it.key }.distinct().size == flags.size)
        return this
    }

    fun restriction(appVersion: String): CatalogResult.Restricted? = when {
        !catalogEnabled -> CatalogResult.Restricted.CATALOG_DISABLED
        maintenance -> CatalogResult.Restricted.MAINTENANCE
        !supportsApp(appVersion) -> CatalogResult.Restricted.UPDATE_REQUIRED
        else -> null
    }

    fun supportsApp(version: String): Boolean {
        val installed = parseVersion(version) ?: return false
        val required = parseVersion(minimumAppVersion) ?: return false
        for (i in installed.indices) {
            if (installed[i] != required[i]) return installed[i] > required[i]
        }
        return true
    }

    // Server pack range applies to remote exchange, not to reading an already
    // installed and locally compatible pack. No durable pack is installed by IMP-012.
    fun supportsRemotePack(schema: Int): Boolean = schema in minimumPackSchema..maximumPackSchema

    private fun parseVersion(value: String): List<Int>? {
        if (!value.matches(Regex("[0-9]{1,6}\\.[0-9]{1,6}\\.[0-9]{1,6}"))) return null
        return value.split('.').map { it.toInt() }
    }
}

internal data class CapabilitySnapshot(val policy: MobileCapabilities, val entityTag: String?)

internal fun interface MobileCapabilitySource {
    suspend fun read(previous: CapabilitySnapshot?): CatalogResult<CapabilitySnapshot>
}

/** One in-memory policy per environment. No startup request, automatic retry or stale enabled flag. */
internal class MobileCapabilityGate(
    private val source: MobileCapabilitySource,
    private val appVersion: String,
    private val nowMillis: () -> Long = run {
        val origin = TimeSource.Monotonic.markNow()
        val clock: () -> Long = { origin.elapsedNow().inWholeMilliseconds }
        clock
    },
) {
    private val mutex = Mutex()
    private var snapshot: CapabilitySnapshot? = null
    private var savedAt = 0L
    private var legacyAt: Long? = null

    suspend fun restriction(): CatalogResult<Nothing>? = mutex.withLock {
        val current = snapshot
        if (current != null && isFresh(current)) return@withLock current.policy.restriction(appVersion)
        if (current == null && legacyAt?.let { nowMillis() - it in 0 until 60_000L } == true) {
            return@withLock null
        }
        when (val result = source.read(current)) {
            is CatalogResult.Data -> {
                val candidate = result.value
                // The source is not trusted to have validated its policy.
                if (runCatching { candidate.policy.validated() }.isFailure) {
                    return@withLock current?.policy?.restriction(appVersion) ?: CatalogResult.InvalidResponse
                }
                snapshot = candidate
                savedAt = nowMillis()
                legacyAt = null
                candidate.policy.restriction(appVersion)
            }
            is CatalogResult.HttpError -> {
                // The old API's authenticated fallback policy also challenges unknown
                // routes with 401. Only this anonymous policy lookup can use the legacy
                // path, and only before any valid mobile policy has been observed.
                // This does not authorize anything: the public catalogue still enforces
                // its own access checks. Optional flags remain disabled.
                if (current == null && (result.status == 404 || result.status == 401)) {
                    legacyAt = nowMillis()
                    null
                } else current?.policy?.restriction(appVersion) ?: result
            }
            else -> current?.policy?.restriction(appVersion) ?: when (result) {
                CatalogResult.NetworkError -> CatalogResult.NetworkError
                CatalogResult.InvalidResponse -> CatalogResult.InvalidResponse
                CatalogResult.Unconfigured -> CatalogResult.Unconfigured
                is CatalogResult.Restricted -> result
                else -> CatalogResult.InvalidResponse
            }
        }
    }

    suspend fun isFlagEnabled(key: String): Boolean = mutex.withLock {
        snapshot?.takeIf { isFresh(it) && it.policy.restriction(appVersion) == null }
            ?.policy?.flags?.any { it.key == key && it.isEnabled } == true
    }

    private fun isFresh(value: CapabilitySnapshot): Boolean =
        nowMillis() - savedAt in 0 until value.policy.ttlSeconds * 1000L
}
