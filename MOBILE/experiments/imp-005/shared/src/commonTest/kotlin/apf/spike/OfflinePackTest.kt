package apf.spike

import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertNull

class OfflinePackTest {
    private val fixture = OfflineFixture.content.encodeToByteArray()
    private val fakeDigest = PackDigest { bytes ->
        if (bytes.contentEquals(fixture)) OfflineFixture.trustedSha256 else "other"
    }

    @Test
    fun installsAndReadsBoundedFixture() {
        val store = MemoryStore()
        val installer = OfflinePackInstaller(fakeDigest, store)
        assertEquals(PackInstallResult.INSTALLED, installer.install(fixture, OfflineFixture.trustedSha256))
        assertEquals("synthetic-demo", installer.readFixture()?.parkId)
        assertEquals(2, installer.readFixture()?.points?.size)
    }

    @Test
    fun corruptionDoesNotReplacePreviousPack() {
        val store = MemoryStore()
        val installer = OfflinePackInstaller(fakeDigest, store)
        installer.install(fixture, OfflineFixture.trustedSha256)
        val corrupt = fixture.copyOf().apply { this[0] = 0 }
        assertEquals(PackInstallResult.INVALID_CHECKSUM, installer.install(corrupt, OfflineFixture.trustedSha256))
        assertContentEquals(fixture, store.read())
    }

    @Test
    fun oversizedPackIsRejectedBeforeStorage() {
        val store = MemoryStore()
        val installer = OfflinePackInstaller(fakeDigest, store)
        assertEquals(PackInstallResult.INVALID_CONTENT, installer.install(ByteArray(65537), "other"))
        assertNull(store.read())
    }

    @Test
    fun rejectsDuplicateIdsEvenWithMatchingDigest() {
        val invalid = OfflineFixture.content.replace("\"id\":\"ride\"", "\"id\":\"entry\"").encodeToByteArray()
        val store = MemoryStore()
        val installer = OfflinePackInstaller(PackDigest { "matching" }, store)
        assertEquals(PackInstallResult.INVALID_CONTENT, installer.install(invalid, "matching"))
        assertNull(store.read())
    }

    @Test
    fun storageFailureDoesNotClaimSuccess() {
        val store = MemoryStore()
        val installer = OfflinePackInstaller(fakeDigest, store)
        installer.install(fixture, OfflineFixture.trustedSha256)
        store.fail = true
        assertEquals(PackInstallResult.STORAGE_FAILURE, installer.install(fixture, OfflineFixture.trustedSha256))
        assertContentEquals(fixture, store.read())
    }

    private class MemoryStore : DemoPackStore {
        private var value: ByteArray? = null
        var fail = false
        override fun replace(bytes: ByteArray) {
            check(!fail)
            value = bytes.copyOf()
        }
        override fun read(): ByteArray? = value?.copyOf()
    }
}
