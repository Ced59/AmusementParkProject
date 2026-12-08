package apf.mobile.infrastructure.pack.local

import java.util.zip.CRC32
import java.util.zip.DataFormatException
import java.util.zip.Inflater

/**
 * Exact single-member gzip profile emitted by the current .NET pack builder:
 * fixed header, DEFLATE, no optional flags, CRC32 and ISIZE trailer.
 * Reject concatenation/trailing bytes and optional header variants rather than silently accepting
 * them. No allocation proportional to an attacker-controlled expansion beyond the pilot bound.
 */
internal object AndroidLocalPackGzipDecoder : LocalPackGzipDecoder {
    override fun expand(compressed: ByteArray, expectedBytes: Int): ByteArray {
        require(expectedBytes in 1..256 * 1024 && compressed.size in 18..256 * 1024) { "gzip_size" }
        require(compressed[0].toInt() and 255 == 0x1f &&
            compressed[1].toInt() and 255 == 0x8b &&
            compressed[2].toInt() and 255 == 8 && compressed[3].toInt() == 0) { "gzip_header" }
        val trailer = compressed.size - 8
        require(uint32(compressed, trailer + 4) == expectedBytes.toLong()) { "gzip_isize" }
        val inflater = Inflater(true)
        try {
            inflater.setInput(compressed, 10, trailer - 10)
            val output = ByteArray(expectedBytes)
            var offset = 0
            while (!inflater.finished() && offset < output.size) {
                val count = inflater.inflate(output, offset, output.size - offset)
                require(count > 0 || inflater.finished()) { "gzip_truncated" }
                offset += count
            }
            if (!inflater.finished()) {
                // Consume only the end marker; any additional output is rejected.
                val overflow = ByteArray(1)
                require(inflater.inflate(overflow) == 0 && inflater.finished()) { "gzip_overflow" }
            }
            require(offset == expectedBytes && inflater.remaining == 0) { "gzip_length" }
            val crc = CRC32().apply { update(output) }.value
            require(crc == uint32(compressed, trailer)) { "gzip_crc" }
            return output
        } catch (_: DataFormatException) {
            throw IllegalArgumentException("gzip_invalid")
        } finally {
            inflater.end()
        }
    }

    private fun uint32(bytes: ByteArray, offset: Int): Long {
        var result = 0L
        repeat(4) { index -> result = result or ((bytes[offset + index].toLong() and 255L) shl (8 * index)) }
        return result
    }
}
