package apf.mobile.infrastructure.contract.pack

import kotlinx.coroutines.flow.MutableStateFlow
import kotlin.time.Instant
import kotlin.time.Duration.Companion.milliseconds

/**
 * One-shot challenge for a separately approved UTC authority. The caller must
 * generate a fresh 32-byte cryptographic nonce, establish the authority key
 * independently of the pack server, and capture monotonic samples immediately
 * before sending and after receiving. No wall time or HTTP Date fallback.
 *
 * Signed UTF-8 payload: APF-PILOT-UTC-V1 LF, canonical base64url nonce LF,
 * earliest UTC instant LF, latest UTC instant LF. Signature is raw P-256 r||s.
 * A response is consumed even on error. No networking or authority provisioned.
 */
internal class PilotUtcChallenge(
    nonce: ByteArray,
    private val sent: PilotMonotonicSample,
    private val authorityKeyId: String,
    private val verifier: PackSignatureVerifier,
) {
    val nonceBase64Url: String
    private val consumed = MutableStateFlow(false)

    init {
        require(nonce.size == 32)
        require(Regex("[A-Za-z0-9][A-Za-z0-9_-]{0,95}").matches(authorityKeyId))
        nonceBase64Url = PackContractReader.encodeBase64Url(nonce.copyOf())
    }

    fun accept(
        payload: ByteArray,
        signature: ByteArray,
        received: PilotMonotonicSample,
        maximumAgeMillis: Long,
        sample: () -> PilotMonotonicSample?,
    ): PilotAnchoredClock? {
        if (!consumed.compareAndSet(false, true)) return null
        if (received.bootSession != sent.bootSession || received.elapsedMillis < sent.elapsedMillis) return null
        val roundTrip = received.elapsedMillis - sent.elapsedMillis
        if (roundTrip > 3000L || payload.size !in 1..256 || signature.size != 64) return null
        val bytes = payload.copyOf()
        if (bytes.any { it.toInt() !in 32..126 && it.toInt() != 10 }) return null
        return try {
            if (!verifier.verify(authorityKeyId, bytes, signature.copyOf())) return null
            val lines = bytes.decodeToString().split('\n')
            if (lines.size != 5 || lines[0] != "APF-PILOT-UTC-V1" ||
                lines[1] != nonceBase64Url || lines[4].isNotEmpty()) return null
            val earliest = Instant.parse(lines[2])
            val latest = Instant.parse(lines[3])
            if (earliest > latest || latest - earliest > 1000.milliseconds) return null
            // At receipt, the signed sampling interval can be older by at most
            // the entire round trip, plus conservative drift/quantization margin.
            val upper = latest + (roundTrip + 3L).milliseconds
            PilotAnchoredClock(PilotTrustedTime(earliest, upper), received, maximumAgeMillis, sample)
        } catch (_: Exception) {
            null
        }
    }
}
