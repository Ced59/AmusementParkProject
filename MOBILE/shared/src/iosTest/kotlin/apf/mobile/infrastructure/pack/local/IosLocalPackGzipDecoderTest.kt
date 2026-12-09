package apf.mobile.infrastructure.pack.local

import apf.mobile.infrastructure.contract.pack.PackSyntheticFixture
import kotlin.io.encoding.Base64
import kotlin.io.encoding.ExperimentalEncodingApi
import kotlin.test.*

@OptIn(ExperimentalEncodingApi::class)
class IosLocalPackGzipDecoderTest {
    private val fixture = Base64.decode(PackSyntheticFixture.catalogBase64)

    @Test fun expandsRealFixtureAndRejectsBadLength() {
        val raw = IosLocalPackGzipDecoder.expand(fixture, 63)
        assertEquals(63, raw.size)
        assertTrue(raw.decodeToString().contains("fixture-park"))
        assertFailsWith<IllegalArgumentException> { IosLocalPackGzipDecoder.expand(fixture, 62) }
    }

    @Test fun rejectsCorruptCrcTruncationAndTrailingMembers() {
        val badCrc = fixture.copyOf().also { it[it.size - 8] = (it[it.size - 8].toInt() xor 1).toByte() }
        val badFlags = fixture.copyOf().also { it[3] = 4 }
        val forgedSize = fixture.copyOf().also {
            it[it.size - 4] = 1
            it[it.size - 3] = 0
            it[it.size - 2] = 0
            it[it.size - 1] = 0
        }
        for (invalid in listOf(badCrc, badFlags, fixture.copyOf(fixture.size - 1), fixture + fixture, fixture + byteArrayOf(0))) {
            assertFailsWith<IllegalArgumentException> { IosLocalPackGzipDecoder.expand(invalid, 63) }
        }
        assertFailsWith<IllegalArgumentException> { IosLocalPackGzipDecoder.expand(forgedSize, 1) }
        assertFailsWith<IllegalArgumentException> { IosLocalPackGzipDecoder.expand(fixture, 256 * 1024 + 1) }
    }
}
