package apf.mobile.infrastructure.contract.pack

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.async
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.test.runTest
import kotlin.test.*
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant

class PilotWithdrawalSessionTest {
    private val utc = Instant.parse("2026-12-15T09:00:00Z")
    private val signature = ByteArray(64) { 7 }
    private val verifier = PackSignatureVerifier { key, _, sig ->
        key == "withdrawal" && sig.contentEquals(signature)
    }

    private fun response(nonce: String, sequence: Long = 1, ids: List<String> = listOf("r1")) =
        PilotWithdrawalResponse((listOf("APF-PILOT-WITHDRAWALS-V1", nonce, "park", "fr",
            "essential", sequence.toString(), utc.toString(), (utc + 60.seconds).toString()) +
            ids).joinToString("\n", postfix = "\n").encodeToByteArray(), signature.copyOf())

    private class Store : PilotWithdrawalReceiptStore {
        var bytes: ByteArray? = byteArrayOf() // authenticated initial sentinel in this test double
        var deny = false
        override suspend fun readAuthenticated() = bytes?.copyOf()
        override suspend fun compareAndReplaceAuthenticated(expected: ByteArray, replacement: ByteArray): Boolean {
            if (deny || bytes?.contentEquals(expected) != true) return false
            bytes = replacement.copyOf()
            return true
        }
    }

    @Test fun expiredHistorySurvivesReopeningAndRejectsRollbackAndOmission() = runTest {
        val store = Store()
        var now: PilotTrustedTime? = PilotTrustedTime(utc, utc)
        var sequence = 2L
        var ids = listOf("r1")
        var count = 0
        fun session() = PilotWithdrawalSession("park", "withdrawal", verifier, store,
            { ByteArray(32) { (++count).toByte() } }, { PilotMonotonicSample("boot", 1000) },
            { now }) { response(it, sequence, ids) }

        val first = session()
        assertTrue(first.refresh())
        assertEquals(2L, first.freshSnapshot()?.sequence)
        now = PilotTrustedTime(utc + 61.seconds, utc + 61.seconds)
        assertNull(first.freshSnapshot())
        first.close()
        val reopened = session()
        now = null
        assertTrue(reopened.restoreKnown())
        assertEquals(setOf("r1"), reopened.knownSnapshot()?.revisionIds)
        assertNull(reopened.freshSnapshot())
        now = PilotTrustedTime(utc, utc)
        sequence = 1
        assertFalse(reopened.refresh())
        sequence = 3
        ids = emptyList()
        assertFalse(reopened.refresh())
        ids = listOf("r1", "r2")
        assertTrue(reopened.refresh())
        assertEquals(setOf("r1", "r2"), reopened.freshSnapshot()?.revisionIds)
    }

    @Test fun unavailableOrCorruptHistoryAndFailedCasNeverAuthorize() = runTest {
        val store = Store()
        var calls = 0
        val session = PilotWithdrawalSession("park", "withdrawal", verifier, store,
            { ByteArray(32) }, { PilotMonotonicSample("boot", 1000) },
            { PilotTrustedTime(utc, utc) }) { calls++; response(it) }
        // Fresh install without enrolment: refresh fails closed and never
        // initializes/resets the missing historical state by itself.
        store.bytes = null
        assertFalse(session.refresh())
        assertNull(store.bytes)
        assertFalse(session.recheckLocal())
        assertNull(store.bytes)
        store.bytes = "corrupt".encodeToByteArray()
        assertFalse(session.refresh())
        assertEquals(0, calls)
        store.bytes = byteArrayOf()
        store.deny = true
        assertFalse(session.refresh())
        assertNull(session.freshSnapshot())
        store.deny = false
        assertTrue(session.refresh())
        store.bytes = byteArrayOf()
        assertFalse(session.refresh()) // cannot silently reset known high-water
        assertEquals(setOf("r1"), session.knownSnapshot()?.revisionIds)
        assertNull(session.freshSnapshot())
    }

    @Test fun concurrentRefreshAndCancellationNeverPublishLateFreshness() = runTest {
        val store = Store()
        val entered = CompletableDeferred<Unit>()
        val resume = CompletableDeferred<Unit>()
        val session = PilotWithdrawalSession("park", "withdrawal", verifier, store,
            { ByteArray(32) }, { PilotMonotonicSample("boot", 1000) },
            { PilotTrustedTime(utc, utc) }) { entered.complete(Unit); resume.await(); response(it) }
        val refresh = async(start = CoroutineStart.UNDISPATCHED) { session.refresh() }
        entered.await()
        assertFalse(session.refresh())
        refresh.cancelAndJoin()
        assertNull(session.freshSnapshot())
        assertTrue(store.bytes!!.isEmpty())
        session.close()
        assertFalse(session.refresh())
    }

    @Test fun receiptReauthenticatesOriginalBytesAndScope() {
        val nonce = PackContractReader.encodeBase64Url(ByteArray(32))
        val response = response(nonce)
        val receipt = PilotWithdrawalReceipt.encode(response.payload, response.signature)
        val restored = assertNotNull(PilotWithdrawalReceipt.restoreAuthenticated(receipt,
            "park", "withdrawal", verifier))
        assertEquals(1L, restored.sequence)
        assertNull(PilotWithdrawalReceipt.restoreAuthenticated(receipt, "other", "withdrawal", verifier))
        assertNull(PilotWithdrawalReceipt.restoreAuthenticated(receipt, "park", "wrong", verifier))
        assertNull(PilotWithdrawalReceipt.restoreAuthenticated(receipt + byteArrayOf(10),
            "park", "withdrawal", verifier))
        assertNull(PilotWithdrawalReceipt.restoreAuthenticated(receipt, "park", "withdrawal",
            PackSignatureVerifier { _, _, _ -> false }))
    }

    @Test fun localRecheckCannotRenewPermissionOrDropPermanentRestrictions() = runTest {
        val store = Store()
        var now = utc
        var calls = 0
        fun open() = PilotWithdrawalSession("park", "withdrawal", verifier, store,
            { ByteArray(32) }, { PilotMonotonicSample("boot", 1000) },
            { PilotTrustedTime(now, now) }) { calls++; response(it) }
        val session = open()
        val registry = """{"ValidUntilUtc":"2027-01-01T00:00:00Z","Keys":[{"Id":"pack","SpkiBase64Url":"${PackSyntheticFixture.publicKeySpkiBase64Url}","NotBeforeUtc":"2026-12-01T00:00:00Z","NotAfterUtc":"2027-01-01T00:00:00Z"}],"Revoked":[]}""".encodeToByteArray()
        val pin = packSha256 { it(registry, registry.size) }
            .joinToString("") { (it.toInt() and 255).toString(16).padStart(2, '0') }
        val pinned = PinnedPilotTrust(pin, registry, "park", "fr", "android", "0.2.0",
            setOf("static")) { PilotTrustedTime(now, now) }
        val trust = PilotWithdrawalTrust(pinned, session)
        assertFails { trust.policy(0) }
        assertTrue(session.refresh())
        assertTrue(session.recheckLocal())
        assertEquals(setOf("r1", "static"), trust.policy(0).revokedRevisionIds)
        val restored = open()
        assertTrue(restored.recheckLocal())
        assertNull(restored.freshSnapshot())
        assertFails { PilotWithdrawalTrust(pinned, restored).policy(0) }
        now = utc + 60.seconds
        assertTrue(session.recheckLocal())
        assertFails { trust.policy(0) }
        assertEquals(setOf("r1", "static"), trust.trust().knownRevisionWithdrawals())
        assertEquals(1, calls)
        store.bytes = null
        assertFalse(session.recheckLocal())
        assertFails { trust.policy(0) }
        assertEquals(setOf("r1", "static"), trust.trust().knownRevisionWithdrawals())
    }
}
