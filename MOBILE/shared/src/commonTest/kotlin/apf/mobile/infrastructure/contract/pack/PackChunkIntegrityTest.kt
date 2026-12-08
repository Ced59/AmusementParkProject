package apf.mobile.infrastructure.contract.pack

import kotlin.io.encoding.Base64
import kotlin.io.encoding.ExperimentalEncodingApi
import kotlinx.serialization.json.Json
import kotlin.test.*

@OptIn(ExperimentalEncodingApi::class)
class PackChunkIntegrityTest {
    private val chunk = Json.decodeFromString<PackManifestV1>(PackSyntheticFixture.payload).chunks.single()
    private val bytes = Base64.decode(PackSyntheticFixture.catalogBase64)

    private fun reader(source: ByteArray, fragment: Int = 7): (ByteArray, Int) -> Int {
        var offset = 0
        return { buffer, limit ->
            if (offset == source.size) -1 else {
                val count = minOf(fragment, limit, source.size - offset)
                source.copyInto(buffer, 0, offset, offset + count)
                offset += count
                count
            }
        }
    }

    @Test fun exactCrossPlatformChunk() {
        PackChunkIntegrity.verifyTransfer(chunk, reader(bytes))
        PackChunkIntegrity.verifyTransfer(chunk, reader(bytes, 1))
        PackChunkIntegrity.verifyTransfer(chunk, reader(bytes, 32768))
    }

    @Test fun corruptedTruncatedAndTrailingChunksRejected() {
        val altered = bytes.copyOf().apply { this[0] = (this[0].toInt() xor 1).toByte() }
        listOf(altered, bytes.copyOf(bytes.size - 1), bytes + byteArrayOf(0)).forEach {
            assertFailsWith<IllegalArgumentException> { PackChunkIntegrity.verifyTransfer(chunk, reader(it)) }
        }
        assertFailsWith<IllegalArgumentException> { PackChunkIntegrity.verifyTransfer(chunk.copy(transferBytes = 50_000_001), reader(bytes)) }
        assertFailsWith<IllegalArgumentException> { PackChunkIntegrity.verifyTransfer(chunk) { _, _ -> 0 } }
        assertFailsWith<IllegalArgumentException> { PackChunkIntegrity.verifyTransfer(chunk) { _, n -> n + 1 } }
    }
}
