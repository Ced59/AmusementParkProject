package apf.mobile.infrastructure.pack.download

import apf.mobile.infrastructure.contract.pack.PackContractReader
import apf.mobile.infrastructure.contract.pack.PackP256Encoding
import apf.mobile.infrastructure.contract.pack.PackStrictJson
import apf.mobile.infrastructure.contract.pack.PackTrustSnapshot
import apf.mobile.infrastructure.contract.pack.packSha256
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/** Independent, exact build-time approval of a candidate UTC authority.
 * The pin is supplied separately from these bytes and the pack approval.
 * Different host/key are necessary checks, not proof of operational independence.
 */
internal class PilotUtcAuthority private constructor(
    val endpoint: PilotApprovedEndpoint,
    val keyId: String,
    private val spki: ByteArray,
) {
    fun verifierKeys(): Map<String, ByteArray> = mapOf(keyId to spki.copyOf())

    fun requireIndependentOf(trust: PackTrustSnapshot) {
        require(!trust.containsKeyMaterial(spki)) { "pilot_utc_pack_key_reuse" }
    }

    companion object {
        fun read(bytes: ByteArray, approvedSha256: String, pack: PilotApprovedConfiguration): PilotUtcAuthority {
            require(bytes.size in 1..4096 && Regex("[a-f0-9]{64}").matches(approvedSha256))
            val snapshot = bytes.copyOf()
            val actual = packSha256 { it(snapshot, snapshot.size) }
                .joinToString("") { (it.toInt() and 255).toString(16).padStart(2, '0') }
            require(actual == approvedSha256) { "pilot_utc_authority_pin" }
            val root = PackStrictJson.parse(snapshot, 4096) as? JsonObject
                ?: throw IllegalArgumentException("pilot_utc_authority")
            require(root.keys == setOf("schema", "endpoint", "keyId", "spkiBase64Url", "appVersion"))
            require(root.string("schema") == "apf-dev-pilot-utc-authority-v1")
            require(root.string("appVersion") == pack.appVersion)
            val endpoint = PilotApprovedEndpoint(root.string("endpoint"))
            require(endpoint.host != pack.endpoint.host) { "pilot_utc_pack_host_reuse" }
            val id = root.string("keyId")
            require(Regex("[A-Za-z0-9][A-Za-z0-9_-]{0,95}").matches(id))
            val key = PackContractReader.decodeBase64Url(root.string("spkiBase64Url"), 200)
            require(PackP256Encoding.isP256Spki(key))
            return PilotUtcAuthority(endpoint, id, key)
        }

        private fun JsonObject.string(key: String): String {
            val value = getValue(key) as? JsonPrimitive ?: throw IllegalArgumentException("pilot_utc_field")
            require(value.isString)
            return value.content
        }
    }
}
