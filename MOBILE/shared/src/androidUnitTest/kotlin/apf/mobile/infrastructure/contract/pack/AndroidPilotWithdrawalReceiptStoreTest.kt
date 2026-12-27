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
        fun store(park: String = "park", authority: String = "withdraw", pin: String = "a".repeat(64),
                  legacyPins: List<String> = emptyList()) =
            AndroidPilotWithdrawalReceiptStore.forTest(root, park, authority, pin, keys, legacyPins) { check(allowSync) }
        fun slot(i: Int) = File(root, "apf-withdrawals-v1.$i")
        fun initMarker() = File(root, "apf-withdrawals-v1.init")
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

    @Test fun pinChangeMigratesCommittedHistoryToTheNewBinding() = runTest {
        exercise {
            val oldPin = "b".repeat(64)
            val newPin = "a".repeat(64)
            assertTrue(store(pin = oldPin).initializeNewInstallation())
            assertTrue(store(pin = oldPin).compareAndReplaceAuthenticated(empty, first))
            // The new pin alone cannot open the legacy-bound record, and a
            // wrong legacy declaration migrates nothing.
            assertNull(store(pin = newPin).readAuthenticated())
            assertNull(store(pin = newPin, legacyPins = listOf("c".repeat(64))).readAuthenticated())
            // Declaring the legacy pin migrates on first read and serves the
            // exact committed history; the store stays fully usable.
            val migrated = store(pin = newPin, legacyPins = listOf(oldPin))
            assertContentEquals(first, migrated.readAuthenticated())
            assertTrue(migrated.compareAndReplaceAuthenticated(first, second))
            // After migration the new pin alone reads the history and the old
            // pin opens nothing (the migration commit replaced the key).
            assertContentEquals(second, store(pin = newPin).readAuthenticated())
            assertNull(store(pin = oldPin).readAuthenticated())
            assertFalse(store(pin = newPin).initializeNewInstallation())
        }
    }

    @Test fun pinChangeMigratesTheEmptyHistorySentinel() = runTest {
        exercise {
            val oldPin = "b".repeat(64)
            assertTrue(store(pin = oldPin).initializeNewInstallation())
            val migrated = store(legacyPins = listOf(oldPin))
            assertContentEquals(empty, migrated.readAuthenticated())
            assertContentEquals(empty, store().readAuthenticated())
            assertNull(store(pin = oldPin).readAuthenticated())
        }
    }

    @Test fun interruptedBeforeFirstKeyCommitIsRecoverable() = runTest {
        exercise {
            // Interruption while making the preparation marker durable:
            // no slot was written yet and no key exists.
            allowSync = false
            assertFalse(store().initializeNewInstallation())
            assertTrue(initMarker().exists())
            assertFalse(slot(0).exists())
            assertNull(store().readAuthenticated())
            // Interruption after the sentinel slot is durable but before the
            // Keystore import commits the first key.
            allowSync = true
            keys.failBefore = true
            assertFalse(store().initializeNewInstallation())
            assertTrue(initMarker().exists())
            assertTrue(slot(0).exists())
            assertNull(keys.active)
            assertNull(store().readAuthenticated())
            // The never-published preparation is discarded and retried.
            keys.failBefore = false
            assertTrue(store().initializeNewInstallation())
            assertFalse(initMarker().exists())
            assertContentEquals(empty, store().readAuthenticated())
            assertFalse(store().initializeNewInstallation())
            assertTrue(store().compareAndReplaceAuthenticated(empty, first))
            // Once committed, losing the key never authorizes a reset.
            keys.active = null
            assertNull(store().readAuthenticated())
            assertFalse(store().initializeNewInstallation())
        }
    }

    @Test fun interruptedAfterFirstKeyCommitKeepsCommittedHistory() = runTest {
        exercise {
            // The key import commits, then the process dies before the
            // preparation marker is retired.
            keys.failAfter = true
            assertFalse(store().initializeNewInstallation())
            assertTrue(initMarker().exists())
            assertContentEquals(empty, store().readAuthenticated())
            keys.failAfter = false
            // Already initialized: no reset, and the stale marker is retired.
            assertFalse(store().initializeNewInstallation())
            assertFalse(initMarker().exists())
            assertTrue(store().compareAndReplaceAuthenticated(empty, first))
            keys.active = null
            assertFalse(store().initializeNewInstallation())
            assertTrue(slot(1).exists())
        }
    }

    @Test fun preparationMarkerNeverAuthorizesDiscardingReceiptSizedHistory() = runTest {
        exercise {
            initMarker().writeBytes(byteArrayOf(1))
            slot(0).writeBytes(ByteArray(30))
            assertFalse(store().initializeNewInstallation())
            assertEquals(30, slot(0).length())
            assertTrue(slot(0).delete())
            slot(1).writeBytes(ByteArray(29))
            assertFalse(store().initializeNewInstallation())
            assertTrue(slot(1).exists())
            assertNull(store().readAuthenticated())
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

    @Test fun symlinkedBaseDirectoryStillInitializes() = runTest {
        exercise {
            // App-data paths may traverse a symlink; the store canonicalizes
            // its base like the pack store instead of failing every check.
            val link = File(root.parentFile, root.name + "-link")
            Files.createSymbolicLink(link.toPath(), root.toPath())
            try {
                val linked = AndroidPilotWithdrawalReceiptStore.forTest(
                    link, "park", "withdraw", "a".repeat(64), keys) { check(allowSync) }
                assertTrue(linked.initializeNewInstallation())
                assertContentEquals(empty, linked.readAuthenticated())
                assertEquals(29, slot(0).length())
            } finally { link.delete() }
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
