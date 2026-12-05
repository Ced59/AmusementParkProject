package apf.spike

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

@Serializable
internal data class DemoPoint(val id: String, val label: String, val latitude: Double, val longitude: Double)

@Serializable
internal data class DemoPack(val schemaVersion: Int, val parkId: String, val revision: Int, val points: List<DemoPoint>)

/** Deliberately fictitious data, not a plan or catalogue of Le Fleury. */
internal object OfflineFixture {
    const val content = """{"schemaVersion":1,"parkId":"synthetic-demo","revision":1,"points":[{"id":"entry","label":"Entrée fictive","latitude":0.0,"longitude":0.0},{"id":"ride","label":"Attraction fictive","latitude":0.001,"longitude":0.001}]}"""
    const val trustedSha256 = "1e96e418e861de21e411e8df087f5bff70ee79b5987b1660b6504bda719ec331"
}

internal fun interface PackDigest {
    fun sha256(bytes: ByteArray): String
}

/** Implementations must replace the active bytes in one durable transaction, or leave them untouched. */
internal interface DemoPackStore {
    fun replace(bytes: ByteArray)
    fun read(): ByteArray?
}

internal enum class PackInstallResult { INSTALLED, INVALID_CHECKSUM, INVALID_CONTENT, STORAGE_FAILURE }

internal class OfflinePackInstaller(private val digest: PackDigest, private val store: DemoPackStore) {
    private val json = Json { ignoreUnknownKeys = false }

    fun install(bytes: ByteArray, expectedSha256: String): PackInstallResult {
        if (bytes.size !in 1..MAX_BYTES) return PackInstallResult.INVALID_CONTENT
        val snapshot = bytes.copyOf()
        if (digest.sha256(snapshot) != expectedSha256) return PackInstallResult.INVALID_CHECKSUM
        if (decode(snapshot) == null) return PackInstallResult.INVALID_CONTENT
        return try {
            store.replace(snapshot)
            PackInstallResult.INSTALLED
        } catch (_: Exception) {
            PackInstallResult.STORAGE_FAILURE
        }
    }

    fun readFixture(): DemoPack? {
        val bytes = store.read() ?: return null
        if (bytes.size !in 1..MAX_BYTES || digest.sha256(bytes) != OfflineFixture.trustedSha256) return null
        return decode(bytes)
    }

    private fun decode(bytes: ByteArray): DemoPack? = try {
        val pack = json.decodeFromString<DemoPack>(bytes.decodeToString(throwOnInvalidSequence = true))
        pack.takeIf {
            it.schemaVersion == 1 && it.parkId == "synthetic-demo" && it.revision > 0 &&
                it.points.size in 1..100 &&
                it.points.map { point -> point.id }.distinct().size == it.points.size &&
                it.points.all { point ->
                    point.id.isNotBlank() && point.id.length <= 64 &&
                        point.label.isNotBlank() && point.label.length <= 120 &&
                        point.latitude in -90.0..90.0 && point.longitude in -180.0..180.0
                }
        }
    } catch (_: Exception) {
        null
    }

    private companion object {
        const val MAX_BYTES = 64 * 1024
    }
}
