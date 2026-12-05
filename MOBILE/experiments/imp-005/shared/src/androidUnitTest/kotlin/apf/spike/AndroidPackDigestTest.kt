package apf.spike

import kotlin.test.Test
import kotlin.test.assertEquals

class AndroidPackDigestTest {
    @Test
    fun bundledFixtureHasPinnedDigest() {
        assertEquals(OfflineFixture.trustedSha256, AndroidPackDigest.sha256(OfflineFixture.content.encodeToByteArray()))
    }
}
