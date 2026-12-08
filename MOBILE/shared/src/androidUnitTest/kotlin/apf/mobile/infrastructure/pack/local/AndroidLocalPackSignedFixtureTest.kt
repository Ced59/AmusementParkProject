package apf.mobile.infrastructure.pack.local

import apf.mobile.infrastructure.contract.pack.*
import kotlinx.serialization.json.*
import java.io.File
import kotlin.test.*
import kotlin.time.Instant

class AndroidLocalPackSignedFixtureTest {
    @Test fun exactDevAssetAuthenticatesAndExpandsAllFourRoles() {
        val path = requireNotNull(System.getProperty("apf.local.recipe.fixture"))
        val fixture = PackStrictJson.parse(File(path).readBytes(), 16 * 1024).jsonObject
        val payload = fixture.getValue("payload").jsonPrimitive.content.encodeToByteArray()
        val signature = fixture.getValue("signature").jsonPrimitive.content
        val chunks = fixture.getValue("chunks").jsonObject
        val key = PackTrustedKey(PackSyntheticFixture.keyId,
            PackContractReader.decodeBase64Url(PackSyntheticFixture.publicKeySpkiBase64Url, 200),
            Instant.parse("2026-12-01T00:00:00Z"), Instant.parse("2027-01-01T00:00:00Z"))
        val trust = PackTrustSnapshot(listOf(key), emptySet(), key.notAfter)
        val envelope = syntheticEnvelope(payload, signature = signature)
        val prepare = LocalPackImportPreparer(AndroidLocalPackGzipDecoder)
        val result = prepare.prepare(envelope, trust, ::AndroidPackSignatureVerifier, syntheticContext()) {
            PackContractReader.decodeBase64Url(chunks.getValue(it.role).jsonPrimitive.content, 2048)
        }
        assertEquals("9141320318d5b4a5f7db417a512b47ad2d11ecdb9582b66104d1be1d9bca59ba", result.payloadSha256)
        assertEquals(3, result.catalog.items.size)
        assertEquals(1, result.catalog.zones.size)
        assertEquals(1, result.catalog.points.size)
        val error = assertFailsWith<IllegalArgumentException> {
            prepare.prepare(envelope, trust, ::AndroidPackSignatureVerifier, syntheticContext()) {
                PackContractReader.decodeBase64Url(chunks.getValue(it.role).jsonPrimitive.content, 2048).also { bytes ->
                    if (it.role == "items") bytes[0] = (bytes[0].toInt() xor 1).toByte()
                }
            }
        }
        assertEquals("chunk_hash", error.message)
    }
}
