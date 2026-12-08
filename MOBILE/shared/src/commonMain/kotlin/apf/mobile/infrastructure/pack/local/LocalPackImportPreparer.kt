package apf.mobile.infrastructure.pack.local

import apf.mobile.infrastructure.contract.pack.*
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/**
 * No SQL or filesystem side effects. Authenticate first; verify exact compressed bytes before
 * expansion; parse only after all four roles have passed. Only the essential four-role pilot
 * is supported here: complete/media/map and partial/unknown formats fail closed.
 * The future atomic installer must revalidate fresh trust and high-water before commit.
 */
internal class LocalPackImportPreparer(private val gzip: LocalPackGzipDecoder) {
    private val roles = setOf("catalog", "zones", "items", "points")
    private val maximum = 256 * 1024

    fun prepare(
        envelope: ByteArray,
        trust: PackTrustSnapshot,
        verifierFactory: (Map<String, ByteArray>) -> PackSignatureVerifier,
        context: PackValidationContext,
        readChunk: (PackManifestV1ChunksItem) -> ByteArray,
    ): PreparedLocalPack {
        require(envelope.size in 1..PackContractReader.maxEnvelopeBytes) { "envelope_size" }
        val immutableEnvelope = envelope.copyOf()
        val manifest = PackContractReader.read(immutableEnvelope, trust, verifierFactory, context)
        require(manifest.tier == "essential" && manifest.chunks.size == roles.size &&
            manifest.chunks.map { it.role }.toSet() == roles) { "unsupported_local_pack" }
        require(manifest.chunks.all {
            it.format == "json-gzip" && it.path == it.role + ".json.gz" &&
                it.transferBytes in 1L..maximum.toLong() &&
                it.expandedBytes in 1L..(if (it.role == "catalog") 4096L else maximum.toLong())
        }) { "local_chunk_limit" }
        val expanded = mutableMapOf<String, ByteArray>()
        for (chunk in manifest.chunks) {
            val supplied = readChunk(chunk)
            require(supplied.size.toLong() == chunk.transferBytes) { "chunk_size" }
            val immutable = supplied.copyOf()
            var offset = 0
            PackChunkIntegrity.verifyTransfer(chunk) { buffer, limit ->
                if (offset == immutable.size) {
                    -1
                } else {
                    val count = minOf(limit, immutable.size - offset)
                    immutable.copyInto(buffer, 0, offset, offset + count)
                    offset += count
                    count
                }
            }
            val plain = gzip.expand(immutable, chunk.expandedBytes.toInt())
            require(plain.size.toLong() == chunk.expandedBytes) { "expanded_size" }
            expanded[chunk.role] = plain.copyOf()
        }
        val catalog = LocalPackCatalogDecoder.decode(manifest.parkId, expanded.getValue("catalog"),
            expanded.getValue("zones"), expanded.getValue("items"), expanded.getValue("points"))
        val payload = PackContractReader.decodeBase64Url(
            PackStrictJson.parse(immutableEnvelope, PackContractReader.maxEnvelopeBytes).jsonObject
                .getValue("payloadBase64Url").jsonPrimitive.content, 240000)
        val digest = packSha256 { update -> update(payload, payload.size) }
            .joinToString("") { (it.toInt() and 255).toString(16).padStart(2, '0') }
        return PreparedLocalPack(manifest, digest, catalog)
    }
}
