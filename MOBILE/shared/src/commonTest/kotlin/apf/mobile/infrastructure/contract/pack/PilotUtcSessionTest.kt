package apf.mobile.infrastructure.contract.pack

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.async
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.test.runTest
import kotlin.test.*
import kotlin.time.Instant

class PilotUtcSessionTest {
    private val utc = Instant.parse("2026-12-11T09:00:00Z")
    private val signature = ByteArray(64) { 7 }

    private fun response(nonce: String) = PilotUtcResponse(
        "APF-PILOT-UTC-V1\n$nonce\n$utc\n$utc\n".encodeToByteArray(), signature.copyOf())

    @Test fun explicitRefreshUsesFreshNonceAndFailureNeverReusesOldAnchor() = runTest {
        var elapsed = 1000L
        var counter = 0
        var calls = 0
        var valid = true
        val nonces = mutableSetOf<String>()
        val session = PilotUtcSession("clock", PackSignatureVerifier { key, _, sig ->
            key == "clock" && sig.contentEquals(signature)
        }, 60000, { ByteArray(32) { (++counter).toByte() } },
            { PilotMonotonicSample("boot", elapsed) }) { nonce ->
            calls++
            assertTrue(nonces.add(nonce))
            elapsed += 100
            if (valid) response(nonce) else response("wrong-nonce")
        }
        assertNull(session.now())
        assertEquals(0, calls)
        assertTrue(session.refresh())
        assertNotNull(session.now())
        valid = false
        assertFalse(session.refresh())
        assertNull(session.now())
        valid = true
        assertTrue(session.refresh())
        assertEquals(3, calls)
        elapsed += 60000
        assertNull(session.now())
    }

    @Test fun concurrentRefreshCannotReplaceAnchorAndCloseRejectsLateResponse() = runTest {
        val entered = CompletableDeferred<String>()
        val resume = CompletableDeferred<Unit>()
        var calls = 0
        val session = PilotUtcSession("clock", PackSignatureVerifier { _, _, _ -> true },
            60000, { ByteArray(32) }, { PilotMonotonicSample("boot", 1000) }) { nonce ->
            calls++
            entered.complete(nonce)
            resume.await()
            response(nonce)
        }
        val refresh = async(start = CoroutineStart.UNDISPATCHED) { session.refresh() }
        entered.await()
        assertFalse(session.refresh())
        assertNull(session.now())
        session.close()
        resume.complete(Unit)
        assertFalse(refresh.await())
        assertFalse(session.refresh())
        assertNull(session.now())
        assertEquals(1, calls)
    }

    @Test fun cancellationAndTimeoutLeaveNoAnchorAndPermitRetry() = runTest {
        var blocked = false
        val never = CompletableDeferred<Unit>()
        val session = PilotUtcSession("clock", PackSignatureVerifier { _, _, _ -> true },
            60000, { ByteArray(32) }, { PilotMonotonicSample("boot", 1000) }) { nonce ->
            if (blocked) never.await()
            response(nonce)
        }
        assertTrue(session.refresh())
        assertNotNull(session.now())
        blocked = true
        val refresh = async(start = CoroutineStart.UNDISPATCHED) { session.refresh() }
        assertNull(session.now())
        refresh.cancelAndJoin()
        assertNull(session.now())
        assertFalse(session.refresh()) // virtual timeout, no transport response
        assertNull(session.now())
        blocked = false
        assertTrue(session.refresh())
        assertNotNull(session.now())
    }

    @Test fun bootChangeAndUnavailableSampleAreDenied() = runTest {
        var reading: PilotMonotonicSample? = PilotMonotonicSample("boot", 1000)
        val session = PilotUtcSession("clock", PackSignatureVerifier { _, _, _ -> true },
            60000, { ByteArray(32) }, { reading }) { nonce -> response(nonce) }
        assertTrue(session.refresh())
        reading = PilotMonotonicSample("other-boot", 1000)
        assertNull(session.now())
        reading = null
        assertFalse(session.refresh())
        assertNull(session.now())
    }
}
