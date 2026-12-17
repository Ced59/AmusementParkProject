package apf.mobile.infrastructure.pack.download

import apf.mobile.infrastructure.contract.pack.PackContractReader
import apf.mobile.infrastructure.contract.pack.PackP256Encoding
import apf.mobile.infrastructure.contract.pack.PackStrictJson
import apf.mobile.infrastructure.contract.pack.PackTrustSnapshot
import apf.mobile.infrastructure.contract.pack.packSha256
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/** Exact build-time approval of a candidate UTC authority. The pin is supplied
 * separately from these bytes and the pack approval. Per DEC-020 the authority
 * shares the pack host/API; separation rests on a distinct signing key, checked
 * against the pack trust snapshot. Same host is not operational independence:
 * a VPS compromise can affect packs and authorities together (accepted risk).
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
            val parsed = readAuthority(bytes, approvedSha256, pack, "apf-dev-pilot-utc-authority-v1")
            return PilotUtcAuthority(parsed.endpoint, parsed.id, parsed.spki)
        }
    }
}

/** A UTC approval alone can never authorize withdrawals. The document explicitly
 * approves the single park/profile served by this nonce-only endpoint. */
internal class PilotWithdrawalAuthority private constructor(
    val endpoint: PilotApprovedEndpoint,
    val keyId: String,
    private val spki: ByteArray,
    val pin: String,
    val parkId: String,
) {
    fun verifierKeys(): Map<String, ByteArray> = mapOf(keyId to spki.copyOf())

    fun requireIndependentOf(trust: PackTrustSnapshot) {
        require(!trust.containsKeyMaterial(spki)) { "pilot_withdrawal_pack_key_reuse" }
    }

    companion object {
        fun read(bytes: ByteArray, approvedSha256: String, pack: PilotApprovedConfiguration): PilotWithdrawalAuthority {
            val parsed = readAuthority(bytes, approvedSha256, pack, "apf-dev-pilot-withdrawals-v1", scoped = true)
            return PilotWithdrawalAuthority(parsed.endpoint, parsed.id, parsed.spki, approvedSha256, pack.parkId)
        }
    }
}

private class AuthorityFields(val endpoint: PilotApprovedEndpoint, val id: String, val spki: ByteArray)

private fun readAuthority(bytes: ByteArray, approvedSha256: String, pack: PilotApprovedConfiguration,
                          schema: String, scoped: Boolean = false): AuthorityFields {
    require(bytes.size in 1..4096 && Regex("[a-f0-9]{64}").matches(approvedSha256))
    val snapshot = bytes.copyOf()
    val actual = packSha256 { it(snapshot, snapshot.size) }
        .joinToString("") { (it.toInt() and 255).toString(16).padStart(2, '0') }
    require(actual == approvedSha256) { "pilot_utc_authority_pin" }
    val root = PackStrictJson.parse(snapshot, 4096) as? JsonObject
        ?: throw IllegalArgumentException("pilot_utc_authority")
    val fields = setOf("schema", "endpoint", "keyId", "spkiBase64Url", "appVersion")
    require(root.keys == if (scoped) fields + setOf("parkId", "locale", "tier") else fields)
    require(root.string("schema") == schema)
    if (scoped) {
        require(root.string("parkId") == pack.parkId && root.string("locale") == "fr" &&
            root.string("tier") == "essential")
    }
    require(root.string("appVersion") == pack.appVersion)
    val endpoint = PilotApprovedEndpoint(root.string("endpoint"))
    // DEC-020 option A: authorities live on the exact approved pack origin.
    // Any other host (including www or a subdomain) is rejected, so a pinned
    // document can never redirect authority traffic elsewhere.
    require(endpoint.baseUrl == pack.endpoint.baseUrl) { "pilot_authority_pack_origin" }
    val id = root.string("keyId")
    require(Regex("[A-Za-z0-9][A-Za-z0-9_-]{0,95}").matches(id))
    val key = PackContractReader.decodeBase64Url(root.string("spkiBase64Url"), 200)
    require(PackP256Encoding.isP256Spki(key))
    return AuthorityFields(endpoint, id, key)
}

private fun JsonObject.string(key: String): String {
    val value = getValue(key) as? JsonPrimitive ?: throw IllegalArgumentException("pilot_utc_field")
    require(value.isString)
    return value.content
}
