package apf.spike

import kotlin.test.Test
import kotlin.test.assertEquals

class IosPackDigestTest {
    @Test
    fun bundledFixtureHasPinnedDigest() {
        assertEquals(OfflineFixture.trustedSha256, IosPackDigest.sha256(OfflineFixture.content.encodeToByteArray()))
    }
}
