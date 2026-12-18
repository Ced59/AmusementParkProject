package apf.mobile.infrastructure.contract.pack

import kotlinx.coroutines.test.runTest
import kotlin.test.*
import kotlin.time.Instant

class PilotLocalRestoreTest {
    private val nonce = ByteArray(32) { it.toByte() }
    private val utc = Instant.parse("2026-12-11T09:00:00Z")
    private val signature = ByteArray(64) { 7 }
    private val payload = "APF-PILOT-UTC-V1\n${PackContractReader.encodeBase64Url(nonce)}\n$utc\n$utc\n"
        .encodeToByteArray()
    private val clockVerifier = PackSignatureVerifier { key, bytes, sig ->
        key == "clock" && bytes.contentEquals(payload) && sig.contentEquals(signature)
    }
    private var elapsed = 1100L
    private var clockCalls = 0
    private var withdrawalCalls = 0

    private fun clock(store: PilotUtcReceiptStore?) = PilotUtcSession("clock", clockVerifier,
        60000, { nonce.copyOf() }, { PilotMonotonicSample("boot:12", elapsed) }, store = store) {
        clockCalls++
        PilotUtcResponse(payload, signature)
    }

    private fun withdrawals(store: WithdrawalStore, clock: PilotUtcSession) =
        PilotWithdrawalSession("park", "withdrawal",
            PackSignatureVerifier { _, _, _ -> false }, store, { ByteArray(32) },
            { PilotMonotonicSample("boot:12", elapsed) }, clock::now) {
            withdrawalCalls++
            null
        }

    @Test fun sameBootReceiptRestoresAnchorLocallyBeforeInspectionOrOpening() = runTest {
        val receipts = UtcStore()
        val first = clock(receipts)
        assertTrue(first.refresh())
        first.close()
        assertEquals(1, clockCalls)

        // Process restart in the same boot: no anchor until the local restore,
        // then authenticated time is available to the lease expiry check
        // without any network request on either session.
        elapsed += 1000
        val reopened = clock(receipts)
        assertNull(reopened.now())
        assertTrue(restorePilotLocalTrust(reopened, withdrawals(WithdrawalStore(), reopened)))
        assertNotNull(reopened.now())
        assertEquals(1, clockCalls)
        assertEquals(0, withdrawalCalls)
    }

    @Test fun unavailableOrExpiredAnchorNeverRefusesTheLocalRestore() = runTest {
        // Memory-only platform (iOS persists no UTC receipt): no anchor, but
        // the proven withdrawal history still authorizes the lease path.
        val memoryOnly = clock(null)
        assertTrue(restorePilotLocalTrust(memoryOnly, withdrawals(WithdrawalStore(), memoryOnly)))
        assertNull(memoryOnly.now())
        assertEquals(0, clockCalls)
        assertEquals(0, withdrawalCalls)

        // Expired receipt (past the authenticated age bound): same outcome,
        // the lease falls back to wall clock bounded by last observed instant.
        val receipts = UtcStore()
        val first = clock(receipts)
        assertTrue(first.refresh())
        first.close()
        elapsed += 61_000
        val reopened = clock(receipts)
        assertTrue(restorePilotLocalTrust(reopened, withdrawals(WithdrawalStore(), reopened)))
        assertNull(reopened.now())
        assertEquals(1, clockCalls)
        assertEquals(0, withdrawalCalls)
    }

    @Test fun unprovenWithdrawalHistoryStillFailsClosedWithRestoredAnchor() = runTest {
        val receipts = UtcStore()
        val first = clock(receipts)
        assertTrue(first.refresh())
        first.close()
        elapsed += 1000
        val reopened = clock(receipts)
        val unproven = WithdrawalStore().apply { bytes = null }
        assertFalse(restorePilotLocalTrust(reopened, withdrawals(unproven, reopened)))
        assertNotNull(reopened.now())
        assertEquals(0, withdrawalCalls)
    }

    // Test doubles for the authenticated storage ports only.
    private class UtcStore : PilotUtcReceiptStore {
        var bytes: ByteArray? = null
        override suspend fun readAuthenticated(): ByteArray? = bytes?.copyOf()
        override suspend fun clear() { bytes = null }
        override suspend fun save(bytes: ByteArray) { this.bytes = bytes.copyOf() }
    }

    private class WithdrawalStore : PilotWithdrawalReceiptStore {
        var bytes: ByteArray? = byteArrayOf() // authenticated initial sentinel
        override suspend fun readAuthenticated() = bytes?.copyOf()
        override suspend fun compareAndReplaceAuthenticated(expected: ByteArray,
                                                            replacement: ByteArray) = false
    }
}
