package apf.mobile.infrastructure.contract.pack

import kotlin.test.*
import kotlin.time.Instant
import kotlin.time.Duration.Companion.milliseconds

class PilotUtcChallengeTest {
    private val sent = PilotMonotonicSample("boot", 1000)
    private val received = PilotMonotonicSample("boot", 1200)
    private val nonce = ByteArray(32) { it.toByte() }
    private val sig = ByteArray(64) { 7 }
    private val utc = Instant.parse("2026-12-11T06:00:00Z")

    private fun payload(n: String, start: String = utc.toString(),
                        end: String = (utc + 100.milliseconds).toString()) =
        "APF-PILOT-UTC-V1\n$n\n$start\n$end\n".encodeToByteArray()

    @Test fun signedChallengeBoundsTimeAtReceiptAndIsOneShot() {
        var expected = byteArrayOf()
        val challenge = PilotUtcChallenge(nonce, sent, "independent-clock",
            PackSignatureVerifier { key, bytes, signature ->
                key == "independent-clock" && bytes.contentEquals(expected) && signature.contentEquals(sig)
            })
        expected = payload(challenge.nonceBase64Url)
        val clock = assertNotNull(challenge.accept(expected, sig, received, 60000) { received })
        val bounds = assertNotNull(clock.now())
        assertEquals(utc - 1.milliseconds, bounds.earliest)
        assertEquals(utc + 304.milliseconds, bounds.latest)
        assertNull(challenge.accept(expected, sig, received, 60000) { received })
    }

    @Test fun wrongChallengeInvalidSignatureAndTimingFailuresAreClosed() {
        fun attempt(receipt: PilotMonotonicSample = received, valid: Boolean = true,
                    makePayload: (String) -> ByteArray = { payload(it) }) {
            val challenge = PilotUtcChallenge(nonce, sent, "independent-clock",
                PackSignatureVerifier { _, _, _ -> valid })
            assertNull(challenge.accept(makePayload(challenge.nonceBase64Url), sig, receipt, 60000) { received })
            assertNull(challenge.accept(payload(challenge.nonceBase64Url), sig, received, 60000) { received })
        }
        attempt(valid = false)
        attempt(makePayload = { payload(PackContractReader.encodeBase64Url(ByteArray(32))) })
        attempt(receipt = PilotMonotonicSample("another-boot", 1200))
        attempt(receipt = PilotMonotonicSample("boot", 999))
        attempt(receipt = PilotMonotonicSample("boot", 4001))
        attempt(makePayload = { payload(it, end = (utc + 1001.milliseconds).toString()) })
        attempt(makePayload = { payload(it, start = (utc + 200.milliseconds).toString()) })
        attempt(makePayload = { payload(it) + byteArrayOf(10) })
    }
}
