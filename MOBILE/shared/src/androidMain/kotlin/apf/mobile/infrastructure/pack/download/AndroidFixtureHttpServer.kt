package apf.mobile.infrastructure.pack.download

import java.io.InputStream
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.util.UUID

/** One request, ephemeral loopback port, unguessable path, no disk/network forwarding.
 * Only the Dev recipe instantiates it with immutable synthetic fixture bytes. */
internal class AndroidFixtureHttpServer(private val bytes: ByteArray, private val etag: String) : AutoCloseable {
    private val listener = ServerSocket(0, 1, InetAddress.getByName("127.0.0.1"))
    private val path = "/" + UUID.randomUUID().toString()
    val url: String = "http://127.0.0.1:${listener.localPort}$path"
    private val worker = Thread {
        try {
            listener.accept().use { socket ->
                socket.soTimeout = 3000
                respond(socket)
            }
        } catch (_: java.io.IOException) {
            // Client cancellation/close or timeout. The client validates exact received bytes.
        }
    }.apply { isDaemon = true; start() }

    init { listener.soTimeout = 5000 }

    private fun respond(socket: Socket) {
        val input = socket.getInputStream()
        val first = line(input) ?: return
        if (first != "GET $path HTTP/1.1") return
        val headers = mutableMapOf<String, String>()
        repeat(24) {
            val value = line(input) ?: return
            if (value.isEmpty()) {
                val range = headers["range"]
                val offset = range?.let { Regex("bytes=([0-9]{1,9})-").matchEntire(it)?.groupValues?.get(1)?.toIntOrNull() }
                val resumed = offset != null && offset in 1 until bytes.size && headers["if-range"] == etag
                val start = if (resumed) checkNotNull(offset) else 0
                val status = if (resumed) "206 Partial Content" else "200 OK"
                val contentRange = if (resumed) "Content-Range: bytes $start-${bytes.lastIndex}/${bytes.size}\r\n" else ""
                val response = "HTTP/1.1 $status\r\nETag: $etag\r\nContent-Type: application/gzip\r\n" +
                    "Content-Length: ${bytes.size - start}\r\n$contentRange" + "Connection: close\r\n\r\n"
                socket.getOutputStream().apply {
                    write(response.encodeToByteArray())
                    write(bytes, start, bytes.size - start)
                    flush()
                }
                return
            }
            val separator = value.indexOf(':')
            if (separator <= 0) return
            val key = value.substring(0, separator).lowercase()
            if (headers.put(key, value.substring(separator + 1).trim()) != null) return
        }
    }

    private fun line(input: InputStream): String? {
        val text = StringBuilder()
        repeat(512) {
            val c = input.read()
            if (c == -1) return null
            if (c == 13) return if (input.read() == 10) text.toString() else null
            if (c !in 32..126) return null
            text.append(c.toChar())
        }
        return null
    }

    override fun close() {
        listener.close()
        worker.join(3500)
        check(!worker.isAlive) { "fixture_server_timeout" }
    }
}
