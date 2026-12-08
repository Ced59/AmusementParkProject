package apf.mobile.infrastructure.pack.local

import apf.mobile.infrastructure.contract.pack.*
import kotlinx.serialization.json.Json
import kotlinx.serialization.encodeToString
import kotlin.test.*
import kotlin.time.Instant

class LocalPackImportPreparerTest {
    private val context = syntheticContext()
    private val trust = PackTrustSnapshot(listOf(PackTrustedKey(
        PackSyntheticFixture.keyId, PackContractReader.decodeBase64Url(PackSyntheticFixture.publicKeySpkiBase64Url, 200),
        Instant.parse("2026-12-01T00:00:00Z"), Instant.parse("2027-01-01T00:00:00Z")
    )), emptySet(), Instant.parse("2027-01-01T00:00:00Z"))

    private val raw = linkedMapOf(
        "catalog" to """{"parkId":"fixture-park","isVisible":true,"name":"Parc fictif"}""".encodeToByteArray(),
        "zones" to "[]".encodeToByteArray(), "items" to "[]".encodeToByteArray(), "points" to "[]".encodeToByteArray(),
    )
    private fun hash(bytes: ByteArray) = packSha256 { update -> update(bytes, bytes.size) }
        .joinToString("") { (it.toInt() and 255).toString(16).padStart(2, '0') }

    // Test doubles exercise ordering and bounds only: identity expansion and a fake signature
    // are not gzip or cryptographic qualification. Actual native adapters are a separate step.
    private val template = Json.decodeFromString<PackManifestV1>(PackSyntheticFixture.payload)
    private val manifest = template.copy(chunks = raw.map { (role, bytes) ->
        template.chunks.single().copy(id = role, role = role, path = role + ".json.gz",
            transferBytes = bytes.size.toLong(), expandedBytes = bytes.size.toLong(), sha256 = hash(bytes),
            etag = "\"" + hash(bytes) + "\"")
    }, totalTransferBytes = raw.values.sumOf { it.size.toLong() },
        totalExpandedBytes = raw.values.sumOf { it.size.toLong() }, requiredFreeBytes = raw.values.sumOf { it.size.toLong() } * 2)
    private fun envelope(m: PackManifestV1 = manifest) = syntheticEnvelope(Json.encodeToString(m).encodeToByteArray())
    private val allow: (Map<String, ByteArray>) -> PackSignatureVerifier = { PackSignatureVerifier { _, _, _ -> true } }

    @Test fun allRolesPassBeforePreparingCatalog() {
        val prepared = LocalPackImportPreparer { bytes, _ -> bytes }.prepare(envelope(), trust, allow, context) {
            raw.getValue(it.role)
        }
        assertEquals("Parc fictif", prepared.catalog.name)
        assertEquals(hash(Json.encodeToString(manifest).encodeToByteArray()), prepared.payloadSha256)
        assertEquals(4, prepared.manifest.chunks.size)
    }

    @Test fun rejectUntrustedEnvelopeBeforeAnyReadOrExpansion() {
        val preparer = LocalPackImportPreparer { _, _ -> error("must not expand") }
        assertFailsWith<IllegalArgumentException> {
            preparer.prepare(envelope(), trust, { PackSignatureVerifier { _, _, _ -> false } }, context) { error("must not read") }
        }
        assertFailsWith<IllegalArgumentException> {
            preparer.prepare(envelope(template), trust, allow, context) { error("must not read") }
        }
    }

    @Test fun corruptedChunkNeverReachesExpansionAndWrongExpansionFails() {
        val preparer = LocalPackImportPreparer { _, _ -> error("must not expand") }
        assertFailsWith<IllegalArgumentException> {
            preparer.prepare(envelope(), trust, allow, context) { raw.getValue(it.role).copyOf().also { b -> b[0] = 0 } }
        }
        assertFailsWith<IllegalArgumentException> {
            LocalPackImportPreparer { _, size -> ByteArray(size + 1) }.prepare(envelope(), trust, allow, context) {
                raw.getValue(it.role)
            }
        }
    }
}
