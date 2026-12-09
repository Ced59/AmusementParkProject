package apf.mobile.infrastructure.pack.local

import kotlinx.cinterop.*
import platform.posix.memset
import platform.zlib.*

/** Native zlib validates the gzip CRC and length. Require the same fixed-header,
 * single-member profile as Android, with an independent hard output limit. */
@OptIn(ExperimentalForeignApi::class)
internal object IosLocalPackGzipDecoder : LocalPackGzipDecoder {
    override fun expand(compressed: ByteArray, expectedBytes: Int): ByteArray {
        require(expectedBytes in 1..256 * 1024 && compressed.size in 18..256 * 1024) { "gzip_size" }
        require((compressed[0].toInt() and 255) == 0x1f &&
            (compressed[1].toInt() and 255) == 0x8b &&
            (compressed[2].toInt() and 255) == 8 && compressed[3].toInt() == 0) { "gzip_header" }
        val output = ByteArray(expectedBytes + 1)
        memScoped {
            val stream = alloc<z_stream>()
            memset(stream.ptr, 0, sizeOf<z_stream>().convert())
            require(inflateInit2_(stream.ptr, 31, zlibVersion()?.toKString(), sizeOf<z_stream>().toInt()) == Z_OK) { "gzip_init" }
            try {
                compressed.usePinned { input ->
                    output.usePinned { destination ->
                        stream.next_in = input.addressOf(0).reinterpret()
                        stream.avail_in = compressed.size.convert()
                        stream.next_out = destination.addressOf(0).reinterpret()
                        stream.avail_out = output.size.convert()
                        require(inflate(stream.ptr, Z_FINISH) == Z_STREAM_END &&
                            stream.avail_in.toInt() == 0 &&
                            stream.total_out.toLong() == expectedBytes.toLong()) { "gzip_invalid" }
                    }
                }
            } finally {
                inflateEnd(stream.ptr)
            }
        }
        return output.copyOf(expectedBytes)
    }
}
