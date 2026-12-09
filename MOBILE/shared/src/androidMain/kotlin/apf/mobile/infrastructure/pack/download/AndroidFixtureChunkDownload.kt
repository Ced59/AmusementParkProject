package apf.mobile.infrastructure.pack.download

import apf.mobile.infrastructure.contract.pack.PackChunkIntegrity
import apf.mobile.infrastructure.contract.pack.PackManifestV1ChunksItem
import java.io.File
import java.io.RandomAccessFile
import java.net.HttpURLConnection
import java.net.Proxy
import java.net.URL

/** Dev-only file transport. The directory is private, scope and filenames come from
 * the authenticated fixed fixture. Never opens a real pack, registry, or journal. */
internal class AndroidFixtureChunkDownload(private val directory: File) {
    var receivedBytes = 0L
        private set
    var resumedBytes = 0L
        private set
    var partialBytes = 0L
        private set

    fun fetch(chunk: PackManifestV1ChunksItem, source: ByteArray, pause: Boolean): ByteArray? {
        require(chunk.role in setOf("catalog", "zones", "items", "points"))
        require(chunk.transferBytes in 1L..262144L && source.size.toLong() == chunk.transferBytes)
        require(Regex("[a-f0-9]{64}").matches(chunk.sha256))
        require(chunk.etag == "\"" + chunk.sha256 + "\"")
        check(directory.isDirectory || directory.mkdir())
        val file = File(directory, chunk.role + "-" + chunk.sha256 + ".part")
        val offset = if (file.exists()) file.length() else 0
        if (offset > chunk.transferBytes) {
            check(file.delete())
            error("download_size")
        }
        if (offset < chunk.transferBytes) {
            AndroidFixtureHttpServer(source, chunk.etag).use { server ->
                val connection = URL(server.url).openConnection(Proxy.NO_PROXY) as HttpURLConnection
                try {
                    connection.instanceFollowRedirects = false
                    connection.useCaches = false
                    connection.connectTimeout = 3000
                    connection.readTimeout = 3000
                    connection.setRequestProperty("Accept-Encoding", "identity")
                    if (offset > 0) {
                        connection.setRequestProperty("Range", "bytes=$offset-")
                        connection.setRequestProperty("If-Range", chunk.etag)
                    }
                    val plan = PackResumePolicy.plan(chunk.transferBytes, chunk.etag, offset,
                        connection.responseCode, connection.getHeaderField("ETag"),
                        connection.getHeaderField("Content-Length")?.toLongOrNull() ?: -1,
                        connection.getHeaderField("Content-Range"), connection.getHeaderField("Content-Encoding"))
                    if (plan.append) resumedBytes += plan.offset
                    RandomAccessFile(file, "rw").use { output ->
                        if (!plan.append) output.setLength(0)
                        check(output.length() == plan.offset)
                        output.seek(plan.offset)
                        connection.inputStream.use { input ->
                            val buffer = ByteArray(8192)
                            val target = if (pause) minOf(plan.bytes, maxOf(1L, plan.bytes / 2)) else plan.bytes
                            var count = 0L
                            while (count < target) {
                                val read = input.read(buffer, 0, minOf(buffer.size.toLong(), target - count).toInt())
                                check(read > 0) { "download_short" }
                                output.write(buffer, 0, read)
                                count += read
                                receivedBytes += read
                            }
                            output.fd.sync()
                            if (count < plan.bytes) {
                                partialBytes = output.length()
                                return null
                            }
                            check(input.read() == -1) { "download_long" }
                        }
                    }
                } finally { connection.disconnect() }
            }
        }
        try {
            require(file.length() == chunk.transferBytes)
            // Bound reads by the signed descriptor, verify the exact immutable copy returned to import.
            val result = ByteArray(chunk.transferBytes.toInt())
            file.inputStream().use { input ->
                var offsetRead = 0
                while (offsetRead < result.size) {
                    val count = input.read(result, offsetRead, result.size - offsetRead)
                    check(count > 0)
                    offsetRead += count
                }
                check(input.read() == -1)
            }
            var cursor = 0
            PackChunkIntegrity.verifyTransfer(chunk) { buffer, limit ->
                if (cursor == result.size) -1 else {
                    val n = minOf(limit, result.size - cursor)
                    result.copyInto(buffer, 0, cursor, cursor + n)
                    cursor += n
                    n
                }
            }
            return result
        } catch (failure: Exception) {
            check(!file.exists() || file.delete())
            throw failure
        }
    }

    fun clear() {
        // Only the four fixed-role SHA filenames; never recurse or touch an installed database.
        if (!directory.exists()) return
        val files = checkNotNull(directory.listFiles())
        for (file in files) {
            check(file.isFile && Regex("(catalog|zones|items|points)-[a-f0-9]{64}\\.part").matches(file.name))
            check(file.delete())
        }
    }
}
