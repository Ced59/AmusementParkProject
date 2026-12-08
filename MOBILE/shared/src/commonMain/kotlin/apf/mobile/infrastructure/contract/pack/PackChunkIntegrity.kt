package apf.mobile.infrastructure.contract.pack

/**
 * Bounded, synchronous contract primitive. Caller supplies a reader returning -1 at EOF
 * and must retain verified bytes immutably before any decompression/import. No network or IO
 * lifecycle here; later download jobs own cancellation, staging and atomic installation.
 */
internal object PackChunkIntegrity {
    fun verifyTransfer(chunk: PackManifestV1ChunksItem, read: (ByteArray, Int) -> Int) {
        require(chunk.transferBytes in 1L..50_000_000L &&
            Regex("[a-f0-9]{64}").matches(chunk.sha256)) { "chunk_descriptor" }
        val digest = packSha256 { update ->
            val buffer = ByteArray(32 * 1024)
            var total = 0L
            while (true) {
                val limit = minOf(buffer.size.toLong(), chunk.transferBytes - total + 1).toInt()
                val count = read(buffer, limit)
                if (count == -1) break
                require(count in 1..limit) { "chunk_read" }
                total += count
                require(total <= chunk.transferBytes) { "chunk_size" }
                update(buffer, count)
            }
            require(total == chunk.transferBytes) { "chunk_size" }
        }
        val hex = digest.joinToString("") { (it.toInt() and 0xff).toString(16).padStart(2, '0') }
        require(hex == chunk.sha256) { "chunk_hash" }
    }
}

/** Platform crypto, not a handwritten SHA-256 implementation. */
internal expect fun packSha256(feed: ((ByteArray, Int) -> Unit) -> Unit): ByteArray
