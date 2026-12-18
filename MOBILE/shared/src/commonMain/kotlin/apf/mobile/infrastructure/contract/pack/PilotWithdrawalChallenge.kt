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
        val proof = PilotWithdrawalReceipt.verifySigned(payload, signature, parkId,
            authorityKeyId, verifier, nonceBase64Url) ?: return null
        if (!proof.isFreshAt(trustedTime) || !proof.preserves(previous)) return null
        return proof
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

    fun isFreshAt(time: PilotTrustedTime): Boolean =
        issued <= time.earliest && time.latest < expires

    fun preserves(previous: PilotWithdrawalSnapshot?): Boolean =
        previous == null || (parkId == previous.parkId && sequence >= previous.sequence &&
            withdrawals.containsAll(previous.withdrawals) &&
            (sequence != previous.sequence || withdrawals == previous.withdrawals))

    init {
        require(pilotWithdrawalId.matches(parkId) && sequence > 0 &&
            issued < expires && expires - issued <= 15.minutes &&
            withdrawals.size <= 128 && withdrawals.all(pilotWithdrawalId::matches))
    }
}

internal val pilotWithdrawalId = Regex("[A-Za-z0-9][A-Za-z0-9_-]{0,95}")
