package apf.mobile.infrastructure.pack.download

import apf.mobile.infrastructure.contract.pack.PackStrictJson
import apf.mobile.infrastructure.contract.pack.packSha256
import apf.mobile.infrastructure.pack.local.PackChoiceScope
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/**
 * Exact owner-approved, immutable build-time pilot configuration.
 * The expected digest must come from the independent approval, not this file,
 * the pack server, preferences or an intent. A null/absent configuration must
 * leave the host disabled. This authenticates bytes against that approval;
 * it does not itself establish operational readiness, trusted UTC or rights.
 */
internal class PilotApprovedConfiguration private constructor(
    val endpoint: PilotApprovedEndpoint,
    val parkId: String,
    val parkName: String,
    val appVersion: String,
    val registrySha256: String,
    private val withdrawals: Set<String>,
) {
    val revokedRevisionIds: Set<String> get() = withdrawals.toSet()

    companion object {
        private val sha = Regex("[a-f0-9]{64}")
        private val id = Regex("[A-Za-z0-9][A-Za-z0-9_-]{0,95}")
        private const val limit = 16 * 1024

        fun read(bytes: ByteArray, independentlyApprovedSha256: String, actualAppVersion: String): PilotApprovedConfiguration {
            require(bytes.size in 1..limit && sha.matches(independentlyApprovedSha256))
            val snapshot = bytes.copyOf()
            val digest = packSha256 { update -> update(snapshot, snapshot.size) }
                .joinToString("") { (it.toInt() and 255).toString(16).padStart(2, '0') }
            require(digest == independentlyApprovedSha256) { "pilot_config_pin" }
            val root = PackStrictJson.parse(snapshot, limit) as? JsonObject
                ?: throw IllegalArgumentException("pilot_config")
            require(root.keys == setOf("schema", "endpoint", "parkId", "parkName", "locale",
                "tier", "appVersion", "registrySha256", "revokedRevisionIds"))
            require(root.string("schema") == "apf-dev-pilot-v1")
            val parkId = root.string("parkId")
            require(root.string("locale") == "fr" && root.string("tier") == "essential")
            PackChoiceScope(parkId, "fr", "essential").validate()
            val name = root.string("parkName")
            require(name.isNotBlank() && name.length <= 160 && name.none { it.isISOControl() })
            val version = root.string("appVersion")
            require(version == actualAppVersion && PilotPackClient("android", version).isValid())
            val registry = root.string("registrySha256")
            require(sha.matches(registry))
            val withdrawn = root.getValue("revokedRevisionIds") as? JsonArray
                ?: throw IllegalArgumentException("pilot_config_withdrawals")
            require(withdrawn.size <= 128)
            val ids = withdrawn.map {
                val value = it as? JsonPrimitive ?: throw IllegalArgumentException("pilot_config_revision")
                require(value.isString && id.matches(value.content))
                value.content
            }
            require(ids.toSet().size == ids.size)
            return PilotApprovedConfiguration(PilotApprovedEndpoint.forProductionPack(root.string("endpoint")),
                parkId, name, version, registry, ids.toSet())
        }

        private fun JsonObject.string(key: String): String {
            val value = getValue(key) as? JsonPrimitive ?: throw IllegalArgumentException("pilot_config_field")
            require(value.isString)
            return value.content
        }
    }
}
