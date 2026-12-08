package apf.mobile.infrastructure.pack.download

/** Transport metadata for a signed descriptor. The caller must still check actual bytes and SHA-256. */
internal data class PackResponsePlan(val append: Boolean, val offset: Long, val bytes: Long)

internal object PackResumePolicy {
    fun plan(total: Long, expectedEtag: String, localBytes: Long, status: Int,
             etag: String?, contentLength: Long, contentRange: String?, encoding: String?): PackResponsePlan {
        require(total in 1L..50_000_000L && localBytes in 0 until total) { "download_size" }
        require(Regex("\"[a-f0-9]{64}\"").matches(expectedEtag) && etag == expectedEtag) { "download_etag" }
        require(encoding == null || encoding.equals("identity", ignoreCase = true)) { "download_encoding" }
        return when (status) {
            200 -> {
                require(contentRange == null && contentLength == total) { "download_length" }
                PackResponsePlan(false, 0, total)
            }
            206 -> {
                require(localBytes > 0 && contentLength == total - localBytes &&
                    contentRange == "bytes $localBytes-${total - 1}/$total") { "download_range" }
                PackResponsePlan(true, localBytes, contentLength)
            }
            else -> throw IllegalArgumentException("download_status")
        }
    }
}
