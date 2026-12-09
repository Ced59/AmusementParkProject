package apf.mobile.infrastructure.pack.local

import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotEquals

class AndroidInstallFixtureTest {
    private fun bytes() = File(requireNotNull(System.getProperty("apf.install.recipe.fixture"))).readBytes()

    @Test fun independentlySignedRevisionsAreDistinctAndMonotone() {
        val fixture = AndroidInstallFixture(bytes())
        val first = fixture.prepare(1, 0)
        val second = fixture.prepare(2, 1)
        assertEquals(1L, first.manifest.revisionSequence)
        assertEquals(2L, second.manifest.revisionSequence)
        assertEquals("Parc fictif — APF Dev R1", first.catalog.name)
        assertEquals("Parc fictif — APF Dev R2", second.catalog.name)
        assertNotEquals(first.payloadSha256, second.payloadSha256)
        assertFailsWith<IllegalArgumentException> { fixture.prepare(1, 2) }
        assertFailsWith<IllegalArgumentException> { fixture.prepare(2, 2) }
    }

    @Test fun tamperedSignatureCannotPrepare() {
        val tampered = bytes().decodeToString().replace(
            "_L-GLBi8D6uuAs0ZkiX6XwHKGtHNFllpXpuUPXUvl74TkPbAshBgCd7Px9rhYlRVwTO1slNahrFYu9AqOXeXdw",
            "AL-GLBi8D6uuAs0ZkiX6XwHKGtHNFllpXpuUPXUvl74TkPbAshBgCd7Px9rhYlRVwTO1slNahrFYu9AqOXeXdw")
        assertFailsWith<IllegalArgumentException> { AndroidInstallFixture(tampered.encodeToByteArray()).prepare(1, 0) }
    }
}
