package apf.mobile.infrastructure.pack.local

import apf.mobile.infrastructure.contract.pack.*
import kotlinx.serialization.json.*
import kotlin.time.Instant

/** A pinned, isolated test trust anchor; never trusted for real catalogue data. */
internal class AndroidInstallFixture(bytes: ByteArray) {
    private val root = PackStrictJson.parse(bytes, 16 * 1024).jsonObject
    private val keyBytes = PackContractReader.decodeBase64Url(
        "MFkwEwYHKoZIzj0CAQYIKoZIzj0DAQcDQgAE8TwIyVMldPLbhyRu7-cE5iaug7BLcylx26n47Nr3ZnnkdXkrCUk1QxUnap_GZnF_S1fy5KNre0I3LXS_NXUbnA", 200)

    init {
        require(root.keys == setOf("publicKey", "revisions") &&
            root.getValue("publicKey").jsonPrimitive.content == PackContractReader.encodeBase64Url(keyBytes) &&
            root.getValue("revisions").jsonArray.size == 2)
    }

    fun prepare(sequence: Long, highWater: Long): PreparedLocalPack {
        require(sequence in 1L..2L)
        val data = root.getValue("revisions").jsonArray[(sequence - 1).toInt()].jsonObject
        require(data.keys == setOf("payload", "signature", "chunks"))
        val end = Instant.parse("2027-01-01T00:00:00Z")
        val key = PackTrustedKey("fixture-only-p256", keyBytes.copyOf(),
            Instant.parse("2026-12-01T00:00:00Z"), end)
        val envelope = buildJsonObject {
            put("keyId", "fixture-only-p256")
            put("algorithm", "ES256-P1363")
            put("payloadBase64Url", PackContractReader.encodeBase64Url(data.getValue("payload").jsonPrimitive.content.encodeToByteArray()))
            put("signatureBase64Url", data.getValue("signature").jsonPrimitive.content)
        }.toString().encodeToByteArray()
        val chunks = data.getValue("chunks").jsonObject
        require(chunks.keys == setOf("catalog", "zones", "items", "points"))
        return LocalPackImportPreparer(AndroidLocalPackGzipDecoder).prepare(
            envelope, PackTrustSnapshot(listOf(key), emptySet(), end), ::AndroidPackSignatureVerifier,
            PackValidationContext("fixture-park", "fr", "essential", "android", "0.2.2",
                Instant.parse("2026-12-08T00:00:00Z"), true, setOf("catalog"), highWater, emptySet())
        ) { chunk -> PackContractReader.decodeBase64Url(chunks.getValue(chunk.role).jsonPrimitive.content, 2048) }
            .also {
                require(it.manifest.revisionSequence == sequence && it.manifest.revisionId == "fixture-r$sequence")
                require(it.payloadSha256 == if (sequence == 1L)
                    "ce79aaf33eb113259809388189a5eead18df8f0365cf970c40517e5f6cc9b037"
                else "9d4be3d2e0086349eb1bfcc5cf3cd9b34d4c3727744256c8642e37a1392348f5")
            }
    }
}
