package apf.mobile.infrastructure.pack.local

/** Platform implementations must stream into a bounded buffer, validate gzip integrity and
 * reject overflow, truncation and trailing data. The caller also checks exact expanded size. */
internal fun interface LocalPackGzipDecoder {
    fun expand(compressed: ByteArray, expectedBytes: Int): ByteArray
}
