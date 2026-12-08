package apf.mobile.infrastructure.contract.pack

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlin.test.*
import kotlin.time.Instant

internal fun syntheticContext() = PackValidationContext(
    "fixture-park", "fr", "essential", "android", "0.2.0",
    Instant.parse("2026-12-08T00:00:00Z"), true, setOf("catalog"), 0, emptySet(),
)

internal fun syntheticEnvelope(
    payload: ByteArray = PackSyntheticFixture.payload.encodeToByteArray(),
    keyId: String = PackSyntheticFixture.keyId,
    algorithm: String = PackSyntheticFixture.algorithm,
    signature: String = PackSyntheticFixture.signatureBase64Url,
): ByteArray = buildJsonObject {
    put("keyId", keyId)
    put("algorithm", algorithm)
    put("payloadBase64Url", PackContractReader.encodeBase64Url(payload))
    put("signatureBase64Url", signature)
}.toString().encodeToByteArray()

class PackContractTest {
    private val fixtureVerifier = PackSignatureVerifier { key, payload, sig ->
        // Common tests exercise ordering and contract behavior, NOT cryptography.
        key == PackSyntheticFixture.keyId &&
            payload.contentEquals(PackSyntheticFixture.payload.encodeToByteArray()) &&
            PackContractReader.encodeBase64Url(sig) == PackSyntheticFixture.signatureBase64Url
    }

    @Test fun validSyntheticManifestAndContext() {
        val m = PackContractReader.read(syntheticEnvelope(), fixtureVerifier, syntheticContext())
        assertEquals("fixture-park", m.parkId)
        assertEquals(79L, m.totalTransferBytes)
        assertEquals(63L, m.totalExpandedBytes)
    }

    @Test fun rejectBeforeBusinessParsing() {
        val invalid = "{".encodeToByteArray()
        var calls = 0
        val reject = PackSignatureVerifier { _, _, _ -> calls++; false }
        val error = assertFailsWith<IllegalArgumentException> {
            PackContractReader.read(syntheticEnvelope(invalid), reject, syntheticContext())
        }
        assertEquals("signature", error.message)
        assertEquals(1, calls)
        assertFailsWith<IllegalArgumentException> {
            PackContractReader.read(syntheticEnvelope(algorithm = "none"), reject, syntheticContext())
        }
        assertEquals(1, calls)
    }

    @Test fun rejectScopeCompatibilityAndRevocation() {
        val c = syntheticContext()
        listOf(c.copy(parkId = "other"), c.copy(locale = "en"), c.copy(appVersion = "0.1.5"),
            c.copy(lastAcceptedSequence = 1), c.copy(revokedRevisionIds = setOf("fixture-r1")),
            c.copy(clockTrusted = false), c.copy(now = Instant.parse("2027-01-02T00:00:00Z"))).forEach {
            assertFailsWith<IllegalArgumentException> { PackContractReader.read(syntheticEnvelope(), fixtureVerifier, it) }
        }
    }

    @Test fun strictJsonRejectsAmbiguousAndOversizedInputs() {
        listOf("{\"x\":1,\"x\":2}", "{\"x\":1,\"\\u0078\":2}", "{\"x\":NaN}", "[1,]", "[] trailing",
            "[".repeat(34) + "0" + "]".repeat(34)).forEach {
            assertFailsWith<IllegalArgumentException> { PackStrictJson.parse(it.encodeToByteArray(), 1024) }
        }
        assertFailsWith<IllegalArgumentException> { PackStrictJson.parse(ByteArray(1025), 1024) }
        assertFailsWith<IllegalArgumentException> { PackContractReader.decodeBase64Url("AB", 4) }
    }

    @Test fun schemaAndSemanticNegativeMutations() {
        val raw = PackSyntheticFixture.payload
        val edits = listOf(
            "\"contractMajor\": 1" to "\"contractMajor\": 2",
            "\"locale\": \"fr\"" to "\"locale\": \"xx\"",
            "\"path\": \"catalog.json.gz\"" to "\"path\": \"../catalog.json.gz\"",
            "\"path\": \"catalog.json.gz\"" to "\"path\": \"catalog.zip\"",
            "\"offline\": true" to "\"offline\": false",
            "\"rightId\": \"fixture-right\"" to "\"rightId\": \"missing\"",
            "\"totalTransferBytes\": 79" to "\"totalTransferBytes\": 1",
            "\"requiredFreeBytes\": 142" to "\"requiredFreeBytes\": 1",
            "\"live\": false" to "\"live\": true",
            "\"map\": false" to "\"map\": true",
            "\"fallbackLocales\": []" to "\"fallbackLocales\": [\"fr\"]",
            "\"catalog\": \"2027-01-01T00:00:00Z\"" to "\"catalog\": null",
        )
        edits.forEach { (from, to) ->
            assertTrue(raw.contains(from))
            val bytes = raw.replace(from, to).encodeToByteArray()
            // Simulate an authentic but semantically invalid payload; never a production verifier.
            assertFailsWith<IllegalArgumentException> {
                PackContractReader.read(syntheticEnvelope(bytes), PackSignatureVerifier { _, _, _ -> true }, syntheticContext())
            }
        }
    }
}
