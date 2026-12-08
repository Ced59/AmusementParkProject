package apf.mobile.infrastructure.contract.pack

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.decodeFromJsonElement
import kotlin.io.encoding.Base64
import kotlin.io.encoding.ExperimentalEncodingApi

/** Must select a trusted key by id, never trust key material supplied by an envelope. */
internal fun interface PackSignatureVerifier {
    fun verify(keyId: String, payload: ByteArray, signature: ByteArray): Boolean
}

/** Disabled contract code; the application does not call it until the later pack pipeline is qualified. */
@OptIn(ExperimentalEncodingApi::class)
internal object PackContractReader {
    const val maxEnvelopeBytes = 256 * 1024
    const val maxPayloadBytes = 180000

    fun read(
        envelopeBytes: ByteArray,
        trust: PackTrustSnapshot,
        factory: (Map<String, ByteArray>) -> PackSignatureVerifier,
        context: PackValidationContext,
    ): PackManifestV1 = read(envelopeBytes, trust.verifier(context, factory), context)

    /** Low-level verifier injection for tests and explicitly established native trust. */
    fun read(
        envelopeBytes: ByteArray,
        verifier: PackSignatureVerifier,
        context: PackValidationContext,
    ): PackManifestV1 {
        val outer = PackStrictJson.parse(envelopeBytes, maxEnvelopeBytes)
        PackSchemaValidator.envelope(outer)
        val envelope = Json.decodeFromJsonElement<PackEnvelopeV1>(outer)
        val payload = decodeBase64Url(envelope.payloadBase64Url, 240000)
        val signature = decodeBase64Url(envelope.signatureBase64Url, 86)
        require(payload.size <= maxPayloadBytes && signature.size == 64) { "signature_size" }
        require(verifier.verify(envelope.keyId, payload, signature)) { "signature" }
        // Do not parse business fields or allocate chunk storage before authenticity.
        val root = PackStrictJson.parse(payload, maxPayloadBytes)
        PackSchemaValidator.manifest(root)
        val manifest = Json.decodeFromJsonElement<PackManifestV1>(root)
        PackManifestValidator.validateNewRevision(manifest, context)
        return manifest
    }

    fun encodeBase64Url(bytes: ByteArray): String = Base64.UrlSafe.encode(bytes).trimEnd('=')

    fun decodeBase64Url(value: String, maximum: Int): ByteArray {
        require(value.isNotEmpty() && value.length <= maximum && value.length % 4 != 1 &&
            value.all { it in "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789-_" }) { "base64url" }
        val decoded = Base64.UrlSafe.decode(value + "=".repeat((4 - value.length % 4) % 4))
        require(encodeBase64Url(decoded) == value) { "base64url_canonical" }
        return decoded
    }
}
