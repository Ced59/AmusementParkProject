package apf.mobile.infrastructure.contract.pack

import kotlinx.coroutines.async
import kotlinx.coroutines.test.runTest
import java.io.File
import java.nio.file.Files
import javax.crypto.SecretKey
import kotlin.test.*

/** Real JVM AES/GCM, private temporary files, fake device key slot and directory sync. */
class AndroidPilotWithdrawalReceiptStoreTest {
    private class Keys : WithdrawalKeys {
        var active: SecretKey? = null
        var failBefore = false
        var failAfter = false
        override fun current() = active
        override fun replace(key: SecretKey) {
            check(!failBefore)
            active = key
            check(!failAfter)
        }
    }

    private class Fixture(val root: File) {
        val keys = Keys()
        val empty = byteArrayOf()
        val first = byteArrayOf(1, 2, 3)
        val second = byteArrayOf(4, 5, 6)
        var allowSync = true
        fun store(park: String = "park", authority: String = "withdraw", pin: String = "a".repeat(64)) =
            AndroidPilotWithdrawalReceiptStore.forTest(root, park, authority, pin, keys) { check(allowSync) }
        fun slot(i: Int) = File(root, "apf-withdrawals-v1.$i")
    }

    private suspend fun exercise(action: suspend Fixture.() -> Unit) {
        val root = Files.createTempDirectory("withdrawal-test").toFile()
        try { Fixture(root).action() } finally { root.deleteRecursively() }
    }

    @Test fun noImplicitEnrollmentAndExactBinding() = runTest {
        exercise {
            assertNull(store().readAuthenticated())
            assertFalse(store().compareAndReplaceAuthenticated(empty, first))
            assertTrue(store().initializeNewInstallation())
            assertFalse(store().initializeNewInstallation())
            assertContentEquals(empty, store().readAuthenticated())
            assertTrue(store().compareAndReplaceAuthenticated(empty, first))
            assertNull(store(park = "other").readAuthenticated())
            assertNull(store(authority = "another").readAuthenticated())
            assertNull(store(pin = "b".repeat(64)).readAuthenticated())
            assertFalse(store().compareAndReplaceAuthenticated(empty, second))
            assertFalse(store().compareAndReplaceAuthenticated(first, empty))
            assertFalse(store().compareAndReplaceAuthenticated(first,
                ByteArray(PilotWithdrawalReceipt.maximumReceiptBytes + 1)))
            assertContentEquals(first, store().readAuthenticated())
            keys.active = null
            assertNull(store().readAuthenticated())
            assertFalse(store().initializeNewInstallation())
        }
    }

    @Test fun interruptedBeforeOrAfterKeyCommitReopensOnlyCommittedGeneration() = runTest {
        exercise {
            assertTrue(store().initializeNewInstallation())
            assertTrue(store().compareAndReplaceAuthenticated(empty, first))
            allowSync = false
            assertFalse(store().compareAndReplaceAuthenticated(first, second))
            assertContentEquals(first, store().readAuthenticated())
            allowSync = true
            keys.failBefore = true
            assertFalse(store().compareAndReplaceAuthenticated(first, second))
            assertContentEquals(first, store().readAuthenticated())
            keys.failBefore = false
            keys.failAfter = true
            assertFalse(store().compareAndReplaceAuthenticated(first, second))
            assertContentEquals(second, store().readAuthenticated())
            keys.failAfter = false
            assertFalse(store().compareAndReplaceAuthenticated(first, first))
        }
    }

    @Test fun diskReplayTamperingAndLossCannotRestoreOlderReceipt() = runTest {
        exercise {
            assertTrue(store().initializeNewInstallation())
            val sentinel = slot(0).readBytes()
            assertTrue(store().compareAndReplaceAuthenticated(empty, first))
            assertTrue(store().compareAndReplaceAuthenticated(first, second))
            val current = slot(0).readBytes()
            slot(0).writeBytes(sentinel)
            assertNull(store().readAuthenticated())
            assertFalse(store().compareAndReplaceAuthenticated(empty, first))
            slot(0).writeBytes(current.copyOf().apply { this[lastIndex] = (last() + 1).toByte() })
            assertNull(store().readAuthenticated())
            slot(0).writeBytes(current)
            assertContentEquals(second, store().readAuthenticated())
            assertTrue(slot(0).delete())
            assertTrue(slot(1).delete())
            assertNull(store().readAuthenticated())
            assertFalse(store().initializeNewInstallation())
        }
    }

    @Test fun competingWritersCannotBothCommit() = runTest {
        exercise {
            assertTrue(store().initializeNewInstallation())
            val a = async { store().compareAndReplaceAuthenticated(empty, first) }
            val b = async { store().compareAndReplaceAuthenticated(empty, second) }
            assertNotEquals(a.await(), b.await())
            assertContentEquals(if (a.await()) first else second, store().readAuthenticated())
        }
    }
}
