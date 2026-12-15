package apf.mobile.infrastructure.contract.pack

import kotlin.test.*
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant

class PilotWithdrawalChallengeTest {
    private val nonce = ByteArray(32) { it.toByte() }
    private val signature = ByteArray(64) { 7 }
    private val sent = PilotMonotonicSample("boot", 1000)
    private val received = PilotMonotonicSample("boot", 1100)
    private val utc = Instant.parse("2026-12-15T09:00:00Z")
    private val time = PilotTrustedTime(utc, utc + 1.seconds)

    private fun challenge(previous: PilotWithdrawalSnapshot? = null, valid: Boolean = true) =
        PilotWithdrawalChallenge(nonce, "park", sent, "independent-withdrawal",
            PackSignatureVerifier { key, _, sig -> valid && key == "independent-withdrawal" &&
                sig.contentEquals(signature) }, previous)

    private fun payload(c: PilotWithdrawalChallenge, sequence: String = "1",
                        ids: List<String> = listOf("r1"), park: String = "park",
                        token: String = c.nonceBase64Url, locale: String = "fr",
                        issued: String = utc.toString(),
                        expiry: String = (utc + 60.seconds).toString()): ByteArray =
        (listOf("APF-PILOT-WITHDRAWALS-V1", token, park, locale, "essential",
            sequence, issued, expiry) + ids).joinToString("\n", postfix = "\n").encodeToByteArray()

    @Test fun exactSignatureNonceAndScopeAreVerifiedAndResponseIsOneShot() {
        var expected = byteArrayOf()
        val c = PilotWithdrawalChallenge(nonce, "park", sent, "independent-withdrawal",
            PackSignatureVerifier { key, bytes, sig -> key == "independent-withdrawal" &&
                bytes.contentEquals(expected) && sig.contentEquals(signature) })
        expected = payload(c)
        val accepted = assertNotNull(c.accept(expected, signature, received, time))
        assertEquals(1L, accepted.sequence)
        assertEquals(setOf("r1"), accepted.revisionIds)
        assertNull(c.accept(expected, signature, received, time))
        val empty = challenge()
        assertTrue(assertNotNull(empty.accept(payload(empty, ids = emptyList()),
            signature, received, time)).revisionIds.isEmpty())
    }

    @Test fun rollbackOmissionAndSameVersionChangeAreRejected() {
        val first = challenge()
        val previous = assertNotNull(first.accept(payload(first, sequence = "2"),
            signature, received, time))
        fun attempt(sequence: String, ids: List<String>): PilotWithdrawalSnapshot? {
            val c = challenge(previous)
            return c.accept(payload(c, sequence = sequence, ids = ids), signature, received, time)
        }
        assertNull(attempt("1", listOf("r1")))
        assertNull(attempt("3", emptyList()))
        assertNull(attempt("2", listOf("r1", "r2")))
        assertEquals(setOf("r1"), assertNotNull(attempt("2", listOf("r1"))).revisionIds)
        assertEquals(setOf("r1", "r2"), assertNotNull(attempt("3", listOf("r1", "r2"))).revisionIds)
    }

    @Test fun malformedOrStaleResponseFailsClosedAndConsumesChallenge() {
        fun reject(valid: Boolean = true, sample: PilotMonotonicSample = received,
                   now: PilotTrustedTime? = time,
                   make: (PilotWithdrawalChallenge) -> ByteArray = { payload(it) }) {
            val c = challenge(valid = valid)
            assertNull(c.accept(make(c), signature, sample, now))
            assertNull(c.accept(payload(c), signature, received, time))
        }
        reject(valid = false)
        reject(now = null)
        reject(sample = PilotMonotonicSample("other", 1100))
        reject(sample = PilotMonotonicSample("boot", 999))
        reject(sample = PilotMonotonicSample("boot", 4001))
        reject { payload(it, park = "other") }
        reject { payload(it, locale = "en") }
        reject { payload(it, token = "wrong") }
        reject { payload(it, sequence = "01") }
        reject { payload(it, sequence = "9223372036854775808") }
        reject { payload(it, ids = listOf("r1", "r1")) }
        reject { payload(it, ids = listOf("r2", "r1")) }
        reject { payload(it, ids = listOf("bad id")) }
        reject { payload(it, ids = List(129) { n -> "r" + n.toString().padStart(3, '0') }) }
        reject { payload(it, issued = (utc + 1.seconds).toString()) }
        reject { payload(it, expiry = time.latest.toString()) }
        reject { payload(it, expiry = (utc + 901.seconds).toString()) }
        reject { payload(it) + byteArrayOf(10) }
        reject { ByteArray(16 * 1024 + 1) }
    }
}
