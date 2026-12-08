package apf.mobile.infrastructure.pack.download

import apf.mobile.infrastructure.contract.pack.PackManifestV1ChunksItem
import java.nio.file.Files
import java.security.MessageDigest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertContentEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.test.assertTrue

class AndroidFixtureChunkDownloadTest {
    private val source = ByteArray(159) { (it * 17).toByte() }
    private val digest = MessageDigest.getInstance("SHA-256").digest(source)
        .joinToString("") { (it.toInt() and 255).toString(16).padStart(2, '0') }
    private val descriptor = PackManifestV1ChunksItem("items", "items", "json-gzip",
        "items.json.gz", source.size.toLong(), 294, digest, "application/gzip", "fixture-right", "\"" + digest + "\"")

    @Test fun loopbackPauseAndResumeAcrossInstances() {
        val root = Files.createTempDirectory("imp018-test").toFile()
        try {
            val first = AndroidFixtureChunkDownload(root)
            assertNull(first.fetch(descriptor, source, true))
            assertEquals(79L, first.receivedBytes)
            assertEquals(79L, first.partialBytes)
            val second = AndroidFixtureChunkDownload(root)
            assertContentEquals(source, second.fetch(descriptor, source, false))
            assertEquals(79L, second.resumedBytes)
            assertEquals(80L, second.receivedBytes)
            val third = AndroidFixtureChunkDownload(root)
            assertContentEquals(source, third.fetch(descriptor, source, false))
            assertEquals(0L, third.receivedBytes)
            third.clear()
            assertTrue(root.listFiles()!!.isEmpty())
        } finally { root.deleteRecursively() }
    }

    @Test fun corruptDownloadedBytesAreRejectedAndRemoved() {
        val root = Files.createTempDirectory("imp018-test").toFile()
        try {
            val corrupt = source.copyOf().apply { this[0] = (this[0].toInt() xor 1).toByte() }
            val download = AndroidFixtureChunkDownload(root)
            val failure = assertFailsWith<IllegalArgumentException> { download.fetch(descriptor, corrupt, false) }
            assertEquals("chunk_hash", failure.message)
            assertTrue(root.listFiles()!!.isEmpty())
        } finally { root.deleteRecursively() }
    }
}
