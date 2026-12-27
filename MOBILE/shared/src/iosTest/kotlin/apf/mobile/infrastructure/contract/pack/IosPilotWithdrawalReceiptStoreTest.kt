package apf.mobile.infrastructure.contract.pack

import apf.mobile.infrastructure.pack.local.IosPilotPrivateFile
import apf.mobile.infrastructure.pack.local.PilotPrivateFile
import apf.mobile.infrastructure.pack.local.ensurePilotDirectory
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.coroutines.test.runTest
import platform.Foundation.*
import kotlin.test.*

/** Real native file lock, explicit Keychain double. No production item touched. */
@OptIn(ExperimentalForeignApi::class)
class IosPilotWithdrawalReceiptStoreTest {
    private class Item : IosWithdrawalKeychain {
        var record: ByteArray? = null
        var unavailable = false
        var ambiguous = false
        override fun read(): ByteArray? {
            check(!unavailable)
            return record?.copyOf()
        }
        override fun add(record: ByteArray): Boolean {
            if (this.record != null) return false
            this.record = record.copyOf()
            return true
        }
        override fun update(record: ByteArray): Boolean {
            if (this.record == null) return false
            this.record = record.copyOf()
            return !ambiguous
        }
    }

    private suspend fun directory(block: suspend (PilotPrivateFile) -> Unit) {
        val base = IosPilotPrivateFile(checkNotNull(IosPilotPrivateFile.canonical(NSTemporaryDirectory())))
            .child("apf-withdrawals-test-" + NSUUID().UUIDString)
        ensurePilotDirectory(base)
        try { block(base) }
        finally { check(NSFileManager.defaultManager.removeItemAtPath(base.path, error = null)) }
    }

    private fun store(base: PilotPrivateFile, item: Item, pin: String = "a".repeat(64)) =
        IosPilotWithdrawalReceiptStore.forTest(base, "park", "authority", pin, item)

    @Test fun missingHistoryIsNotAnEmptySentinelAndStaleCasIsDenied() = runTest {
        directory { base ->
            val item = Item()
            val first = store(base, item)
            assertNull(first.readAuthenticated())
            assertFalse(first.compareAndReplaceAuthenticated(byteArrayOf(), byteArrayOf(1)))
            assertTrue(first.initializeNewInstallation())
            assertFalse(first.initializeNewInstallation())
            assertContentEquals(byteArrayOf(), first.readAuthenticated())
            assertTrue(first.compareAndReplaceAuthenticated(byteArrayOf(), byteArrayOf(1)))
            val reopened = store(base, item)
            assertContentEquals(byteArrayOf(1), reopened.readAuthenticated())
            assertFalse(reopened.compareAndReplaceAuthenticated(byteArrayOf(), byteArrayOf(2)))
            assertFalse(reopened.initializeNewInstallation())
            assertTrue(reopened.compareAndReplaceAuthenticated(byteArrayOf(1), byteArrayOf(2)))
            assertContentEquals(byteArrayOf(2), first.readAuthenticated())
        }
    }

    @Test fun changedBindingCorruptionAndUnavailableKeychainCannotReset() = runTest {
        directory { base ->
            val item = Item()
            val first = store(base, item)
            assertTrue(first.initializeNewInstallation())
            assertTrue(first.compareAndReplaceAuthenticated(byteArrayOf(), byteArrayOf(1)))
            val changed = store(base, item, "b".repeat(64))
            assertNull(changed.readAuthenticated())
            assertFalse(changed.initializeNewInstallation())
            assertFalse(changed.compareAndReplaceAuthenticated(byteArrayOf(1), byteArrayOf(2)))
            item.unavailable = true
            assertNull(first.readAuthenticated())
            assertFalse(first.initializeNewInstallation())
            assertFalse(first.compareAndReplaceAuthenticated(byteArrayOf(1), byteArrayOf(2)))
            item.unavailable = false
            assertContentEquals(byteArrayOf(1), first.readAuthenticated())
            item.record = byteArrayOf(0)
            assertNull(first.readAuthenticated())
            assertFalse(first.initializeNewInstallation())
        }
    }

    @Test fun pinChangeRebindsTheRecordAndPreservesHistory() = runTest {
        directory { base ->
            val item = Item()
            val oldPin = "b".repeat(64)
            val legacy = store(base, item, oldPin)
            assertTrue(legacy.initializeNewInstallation())
            assertTrue(legacy.compareAndReplaceAuthenticated(byteArrayOf(), byteArrayOf(1)))
            // Without the legacy declaration the new pin sees nothing and
            // cannot reset the existing record.
            assertNull(store(base, item).readAuthenticated())
            assertFalse(store(base, item).initializeNewInstallation())
            // With it, the first read re-binds the record to the new pin and
            // serves the exact history; afterwards the new pin alone reads
            // it and the old pin opens nothing.
            val migrated = IosPilotWithdrawalReceiptStore.forTest(base, "park", "authority",
                "a".repeat(64), item, listOf(oldPin))
            assertContentEquals(byteArrayOf(1), migrated.readAuthenticated())
            assertContentEquals(byteArrayOf(1), store(base, item).readAuthenticated())
            assertNull(store(base, item, oldPin).readAuthenticated())
            assertTrue(migrated.compareAndReplaceAuthenticated(byteArrayOf(1), byteArrayOf(2)))
            assertContentEquals(byteArrayOf(2), store(base, item).readAuthenticated())
        }
    }

    @Test fun ambiguousUpdateIsReconciledAndNeverOverwrittenByStaleCaller() = runTest {
        directory { base ->
            val item = Item()
            val first = store(base, item)
            assertTrue(first.initializeNewInstallation())
            item.ambiguous = true
            assertFalse(first.compareAndReplaceAuthenticated(byteArrayOf(), byteArrayOf(3)))
            assertContentEquals(byteArrayOf(3), store(base, item).readAuthenticated())
            assertFalse(first.compareAndReplaceAuthenticated(byteArrayOf(), byteArrayOf(4)))
        }
    }
}
