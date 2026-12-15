package apf.mobile.infrastructure.contract.pack

import kotlinx.coroutines.flow.MutableStateFlow
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant

/**
 * Candidate independent withdrawal protocol, not a provisioned authority.
 * Caller independently authenticates the verifier/key, supplies a fresh
 * cryptographic nonce, trusted UTC bounds at receipt and the last authenticated
 * snapshot for this scope (even if expired).
 *
 * Canonical ASCII payload, LF after each line:
 * APF-PILOT-WITHDRAWALS-V1, nonce (base64url), parkId, fr, essential,
 * positive sequence, issued UTC, expiry UTC, zero to 128 sorted revision IDs.
 * Signature: raw P-256 r||s. IDs are permanent and cumulative.
 * No networking, persistence, installation or activation in this primitive.
 */
internal class PilotWithdrawalChallenge(
    nonce: ByteArray,
    private val parkId: String,
    private val sent: PilotMonotonicSample,
    private val authorityKeyId: String,
    private val verifier: PackSignatureVerifier,
    private val previous: PilotWithdrawalSnapshot? = null,
) {
    val nonceBase64Url: String
    private val consumed = MutableStateFlow(false)

    init {
        require(nonce.size == 32 && pilotWithdrawalId.matches(parkId) &&
            pilotWithdrawalId.matches(authorityKeyId))
        require(previous == null || previous.parkId == parkId)
        nonceBase64Url = PackContractReader.encodeBase64Url(nonce.copyOf())
    }

    fun accept(payload: ByteArray, signature: ByteArray, received: PilotMonotonicSample,
               trustedTime: PilotTrustedTime?): PilotWithdrawalSnapshot? {
        if (!consumed.compareAndSet(false, true)) return null
        if (trustedTime == null || received.bootSession != sent.bootSession ||
            received.elapsedMillis < sent.elapsedMillis ||
            received.elapsedMillis - sent.elapsedMillis > 3000L ||
            payload.size !in 1..16 * 1024 || signature.size != 64) return null
        val bytes = payload.copyOf()
        if (bytes.any { it.toInt() !in 32..126 && it.toInt() != 10 }) return null
        return try {
            if (!verifier.verify(authorityKeyId, bytes.copyOf(), signature.copyOf())) return null
            val lines = bytes.decodeToString().split('\n')
            if (lines.size !in 9..137 || lines.last().isNotEmpty() ||
                lines[0] != "APF-PILOT-WITHDRAWALS-V1" || lines[1] != nonceBase64Url ||
                lines[2] != parkId || lines[3] != "fr" || lines[4] != "essential") return null
            val sequence = lines[5].toLongOrNull() ?: return null
            if (sequence <= 0 || sequence.toString() != lines[5]) return null
            val issued = Instant.parse(lines[6])
            val expires = Instant.parse(lines[7])
            if (issued.toString() != lines[6] || expires.toString() != lines[7] ||
                issued > trustedTime.earliest || trustedTime.latest >= expires ||
                expires <= issued || expires - issued > 15.minutes) return null
            val ids = lines.subList(8, lines.lastIndex)
            if (ids.any { !pilotWithdrawalId.matches(it) } ||
                ids.zipWithNext().any { (a, b) -> a >= b }) return null
            val withdrawals = ids.toSet()
            if (previous != null && (sequence < previous.sequence ||
                    !withdrawals.containsAll(previous.revisionIds) ||
                    (sequence == previous.sequence && withdrawals != previous.revisionIds))) return null
            PilotWithdrawalSnapshot(parkId, sequence, issued, expires, withdrawals)
        } catch (_: Exception) {
            null
        }
    }
}

/** Verified projection only; serializing it is not a trusted durable receipt.
 * Recovery must reauthenticate the original signed proof. */
internal class PilotWithdrawalSnapshot(
    val parkId: String,
    val sequence: Long,
    val issued: Instant,
    val expires: Instant,
    revisionIds: Set<String>,
) {
    private val withdrawals = revisionIds.toSet()
    val revisionIds: Set<String> get() = withdrawals.toSet()

    init {
        require(pilotWithdrawalId.matches(parkId) && sequence > 0 &&
            issued < expires && expires - issued <= 15.minutes &&
            withdrawals.size <= 128 && withdrawals.all(pilotWithdrawalId::matches))
    }
}

private val pilotWithdrawalId = Regex("[A-Za-z0-9][A-Za-z0-9_-]{0,95}")
