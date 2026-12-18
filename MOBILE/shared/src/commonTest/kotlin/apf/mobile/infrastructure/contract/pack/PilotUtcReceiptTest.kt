package apf.mobile.infrastructure.contract.pack

import kotlinx.coroutines.test.runTest
import kotlin.test.*
import kotlin.time.Instant

class PilotUtcReceiptTest {
    private val nonce = ByteArray(32) { it.toByte() }
    private val utc = Instant.parse("2026-12-11T09:00:00Z")
    private val signature = ByteArray(64) { 7 }
    private val sent = PilotMonotonicSample("android:12", 1000)
    private val received = PilotMonotonicSample("android:12", 1100)
    private val payload = "APF-PILOT-UTC-V1\n${PackContractReader.encodeBase64Url(nonce)}\n$utc\n$utc\n".encodeToByteArray()
    private val verifier = PackSignatureVerifier { key, bytes, sig ->
        key == "clock" && bytes.contentEquals(payload) && sig.contentEquals(signature)
    }

    @Test fun receiptRevalidatesSignatureBootAndOriginalAge() {
        val receipt = PilotUtcReceipt.encode(nonce, sent, received, PilotUtcResponse(payload, signature))
        var sample = PilotMonotonicSample("android:12", 2100)
        fun restore(bytes: ByteArray = receipt, key: String = "clock") =
            PilotUtcReceipt.restoreAuthenticated(bytes, key, verifier, 60000) { sample }
        assertNotNull(restore()?.now())
        assertNull(restore(key = "different"))
        assertNull(restore(receipt + byteArrayOf(10)))
        sample = PilotMonotonicSample("android:13", 2100)
        assertNull(restore())
        sample = PilotMonotonicSample("android:12", 1099)
        assertNull(restore())
        sample = PilotMonotonicSample("android:12", 61100)
        assertNull(restore())
    }

    @Test fun reopeningSameBootRestoresWithoutNetworkAndFailedRefreshClearsReceipt() = runTest {
        val store = MemoryStore()
        var elapsed = 1100L
        var calls = 0
        var allowed = true
        fun session() = PilotUtcSession("clock", verifier, 60000, { nonce.copyOf() },
            { PilotMonotonicSample("android:12", elapsed) }, store = store) {
            calls++
            if (allowed) PilotUtcResponse(payload, signature) else null
        }
        val first = session()
        assertTrue(first.refresh())
        first.close()
        assertEquals(1, calls)
        elapsed += 1000
        val reopened = session()
        assertTrue(reopened.restore())
        assertNotNull(reopened.now())
        assertEquals(1, calls)
        allowed = false
        assertFalse(reopened.refresh())
        assertNull(reopened.now())
        assertNull(store.bytes)
        assertFalse(reopened.restore())
        assertFalse(session().restore())
        assertEquals(2, calls)
    }

    @Test fun storageFailureDoesNotPublishAnchor() = runTest {
        val store = MemoryStore().apply { failSave = true }
        val session = PilotUtcSession("clock", verifier, 60000, { nonce.copyOf() },
            { received }, store = store) { PilotUtcResponse(payload, signature) }
        assertFalse(session.refresh())
        assertNull(session.now())
        assertNull(store.bytes)
        assertFalse(session.restore())
    }

    // Test double for the authenticated storage port only; not a crypto or device proof.
    private class MemoryStore : PilotUtcReceiptStore {
        var bytes: ByteArray? = null
        var failSave = false
        override suspend fun readAuthenticated(): ByteArray? = bytes?.copyOf()
        override suspend fun clear() { bytes = null }
        override suspend fun save(bytes: ByteArray) {
            this.bytes = bytes.copyOf()
            check(!failSave)
        }
    }
}
