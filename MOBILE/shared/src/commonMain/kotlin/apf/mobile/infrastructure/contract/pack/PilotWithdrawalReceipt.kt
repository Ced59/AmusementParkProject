package apf.mobile.infrastructure.contract.pack

import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant

/**
 * Original authority-signed proof, not a locally serialized projection.
 * Historical restore deliberately does not require UTC or an unexpired lease:
 * permanent withdrawals are restrictive forever. Only a fresh, one-shot
 * challenge may establish a live response. The storage adapter must separately
 * authenticate the receipt, bind it to the approved scope/authority, and
 * detect missing, corrupt and rolled-back state; no plaintext/import fallback.
 */
internal object PilotWithdrawalReceipt {
    const val maximumPayloadBytes = 16 * 1024
    const val maximumReceiptBytes = 23 * 1024

    fun encode(payload: ByteArray, signature: ByteArray): ByteArray {
        require(payload.size in 1..maximumPayloadBytes && signature.size == 64)
        return ("APF-WITHDRAWAL-RECEIPT-1\n" +
            PackContractReader.encodeBase64Url(payload) + "\n" +
            PackContractReader.encodeBase64Url(signature)).encodeToByteArray()
            .also { require(it.size <= maximumReceiptBytes) }
    }

    /** Restrictions and sequence only. Never treat this as a fresh response. */
    fun restoreAuthenticated(receipt: ByteArray, parkId: String, keyId: String,
                             verifier: PackSignatureVerifier): PilotWithdrawalSnapshot? {
        return try {
            require(receipt.size in 1..maximumReceiptBytes &&
                receipt.all { it.toInt() in 32..126 || it.toInt() == 10 })
            val fields = receipt.decodeToString(throwOnInvalidSequence = true).split('\n')
            require(fields.size == 3 && fields[0] == "APF-WITHDRAWAL-RECEIPT-1")
            val payload = PackContractReader.decodeBase64Url(fields[1], 21846)
            val signature = PackContractReader.decodeBase64Url(fields[2], 86)
            verifySigned(payload, signature, parkId, keyId, verifier, null)
        } catch (_: Exception) { null }
    }

    internal fun verifySigned(payload: ByteArray, signature: ByteArray, parkId: String,
                              keyId: String, verifier: PackSignatureVerifier,
                              expectedNonce: String?): PilotWithdrawalSnapshot? {
        if (payload.size !in 1..maximumPayloadBytes || signature.size != 64 ||
            !pilotWithdrawalId.matches(parkId) || !pilotWithdrawalId.matches(keyId)) return null
        val bytes = payload.copyOf()
        if (bytes.any { it.toInt() !in 32..126 && it.toInt() != 10 }) return null
        return try {
            if (!verifier.verify(keyId, bytes.copyOf(), signature.copyOf())) return null
            val lines = bytes.decodeToString().split('\n')
            if (lines.size !in 9..137 || lines.last().isNotEmpty() ||
                lines[0] != "APF-PILOT-WITHDRAWALS-V1" ||
                (expectedNonce != null && lines[1] != expectedNonce) ||
                lines[2] != parkId || lines[3] != "fr" || lines[4] != "essential") return null
            if (PackContractReader.decodeBase64Url(lines[1], 43).size != 32) return null
            val sequence = lines[5].toLongOrNull() ?: return null
            if (sequence <= 0 || sequence.toString() != lines[5]) return null
            val issued = Instant.parse(lines[6])
            val expires = Instant.parse(lines[7])
            if (issued.toString() != lines[6] || expires.toString() != lines[7] ||
                expires <= issued || expires - issued > 15.minutes) return null
            val ids = lines.subList(8, lines.lastIndex)
            if (ids.any { !pilotWithdrawalId.matches(it) } ||
                ids.zipWithNext().any { (a, b) -> a >= b }) return null
            PilotWithdrawalSnapshot(parkId, sequence, issued, expires, ids.toSet())
        } catch (_: Exception) { null }
    }
}

/**
 * Native port. Android implements this separately from enrolment and provisioning.
 * An empty array means an independently initialized, authenticated empty
 * sentinel, NEVER a missing file/key or a read failure. Null means unavailable.
 * CAS must be atomic, durable, bound to the exact approved authority/scope,
 * refuse stale expected bytes, and never overwrite on authentication failure.
 * An ambiguous write must be reconciled by reading the authenticated state.
 */
internal interface PilotWithdrawalReceiptStore {
    suspend fun readAuthenticated(): ByteArray?
    suspend fun compareAndReplaceAuthenticated(expected: ByteArray, replacement: ByteArray): Boolean
}
