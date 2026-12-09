package apf.mobile.infrastructure.pack.local

import apf.mobile.infrastructure.contract.pack.PackSyntheticFixture
import java.util.Base64
import java.io.ByteArrayOutputStream
import java.util.zip.GZIPOutputStream
import kotlin.test.*

class AndroidLocalPackGzipDecoderTest {
    private val fixture = Base64.getDecoder().decode(PackSyntheticFixture.catalogBase64)

    @Test fun expandsActualGzipFixtureAndChecksExactLength() {
        val bytes = AndroidLocalPackGzipDecoder.expand(fixture, 63)
        assertEquals(63, bytes.size)
        assertTrue(bytes.decodeToString().contains("fixture-park"))
        assertFailsWith<IllegalArgumentException> { AndroidLocalPackGzipDecoder.expand(fixture, 62) }
    }

    @Test fun rejectsCorruptTrailerTruncationAndTrailingMembers() {
        val crc = fixture.copyOf().also { it[it.size - 8] = (it[it.size - 8].toInt() xor 1).toByte() }
        val truncated = fixture.copyOfRange(0, fixture.size - 1)
        val concatenated = fixture + fixture
        val trailing = fixture.copyOfRange(0, fixture.size - 8) + byteArrayOf(0) + fixture.takeLast(8).toByteArray()
        for (invalid in listOf(crc, truncated, concatenated, trailing)) {
            assertFailsWith<IllegalArgumentException> { AndroidLocalPackGzipDecoder.expand(invalid, 63) }
        }
    }

    @Test fun rejectsExpansionBeyondDeclaredBoundEvenWithForgedTrailer() {
        val raw = ByteArray(65_536) { 65 }
        val stream = ByteArrayOutputStream()
        GZIPOutputStream(stream).use { it.write(raw) }
        val compressed = stream.toByteArray()
        // Forge ISIZE=1, while the actual DEFLATE output is much larger.
        compressed[compressed.size - 4] = 1
        compressed[compressed.size - 3] = 0
        compressed[compressed.size - 2] = 0
        compressed[compressed.size - 1] = 0
        assertFailsWith<IllegalArgumentException> { AndroidLocalPackGzipDecoder.expand(compressed, 1) }
        assertFailsWith<IllegalArgumentException> { AndroidLocalPackGzipDecoder.expand(compressed, 256 * 1024 + 1) }
    }
}
