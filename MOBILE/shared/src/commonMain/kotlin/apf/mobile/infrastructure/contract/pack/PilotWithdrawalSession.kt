package apf.mobile.infrastructure.contract.pack

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.withTimeoutOrNull

internal data class PilotWithdrawalResponse(val payload: ByteArray, val signature: ByteArray)

/**
 * Explicit refresh of a separately approved authority. Historical proofs only
 * supply permanent restrictions and high-water, never a fresh permission.
 * The latest verified proof must be persisted before a live result is exposed.
 * Failure invalidates freshness but does not erase the restrictive history.
 * No networking from accessors.
 */
internal class PilotWithdrawalSession(
    private val parkId: String,
    private val authorityKeyId: String,
    private val verifier: PackSignatureVerifier,
    private val store: PilotWithdrawalReceiptStore,
    private val nonce: () -> ByteArray,
    private val sample: () -> PilotMonotonicSample?,
    private val trustedNow: () -> PilotTrustedTime?,
    private val exchange: suspend (String) -> PilotWithdrawalResponse?,
) {
    private class State(val known: PilotWithdrawalSnapshot? = null,
                        val liveReceipt: ByteArray? = null, val closed: Boolean = false)
    private class Baseline(val bytes: ByteArray, val known: PilotWithdrawalSnapshot?)
    private val state = MutableStateFlow(State())
    private val lock = Mutex()

    init {
        require(pilotWithdrawalId.matches(parkId) && pilotWithdrawalId.matches(authorityKeyId))
    }

    /** Restrictions only, including expired proofs. Null is not permission. */
    fun knownSnapshot(): PilotWithdrawalSnapshot? = state.value.known

    fun freshSnapshot(): PilotWithdrawalSnapshot? {
        val current = state.value
        if (current.closed || current.liveReceipt == null) return null
        val time = try { trustedNow() } catch (_: Exception) { null } ?: return null
        val proof = current.known?.takeIf { it.isFreshAt(time) }
        return if (state.value === current) proof else null
    }

    private suspend fun baseline(previous: PilotWithdrawalSnapshot?): Baseline? {
        val raw = store.readAuthenticated() ?: return null
        if (raw.size > PilotWithdrawalReceipt.maximumReceiptBytes) return null
        val bytes = raw.copyOf()
        if (bytes.isEmpty()) return if (previous == null) Baseline(bytes, null) else null
        val restored = PilotWithdrawalReceipt.restoreAuthenticated(bytes, parkId, authorityKeyId, verifier)
            ?: return null
        return if (restored.preserves(previous)) Baseline(bytes, restored) else null
    }

    /** Local only, restores history even if UTC is unavailable. Invalidates live freshness. */
    suspend fun restoreKnown(): Boolean = reload(false)

    /** Local recheck can only retain an existing live challenge, never renew it. */
    suspend fun recheckLocal(): Boolean = reload(true)

    private suspend fun reload(keepLive: Boolean): Boolean {
        if (!lock.tryLock()) return false
        try {
            val previous = state.value
            val attempt = State(previous.known)
            if (previous.closed || !state.compareAndSet(previous, attempt)) return false
            val loaded = baseline(attempt.known) ?: return false
            currentCoroutineContext().ensureActive()
            val live = previous.liveReceipt?.takeIf { keepLive && it.contentEquals(loaded.bytes) &&
                trustedNow()?.let { time -> loaded.known?.isFreshAt(time) } == true }
            return state.compareAndSet(attempt, State(loaded.known, live))
        } catch (cancelled: CancellationException) { throw cancelled }
        catch (_: Exception) { return false }
        finally { lock.unlock() }
    }

    suspend fun refresh(): Boolean {
        if (!lock.tryLock()) return false
        try {
            val previous = state.value
            val attempt = State(previous.known)
            if (previous.closed || !state.compareAndSet(previous, attempt)) return false
            val loaded = baseline(attempt.known) ?: return false
            currentCoroutineContext().ensureActive()
            val historical = State(loaded.known)
            if (!state.compareAndSet(attempt, historical)) return false
            if (trustedNow() == null) return false
            val sent = sample() ?: return false
            val challenge = PilotWithdrawalChallenge(nonce(), parkId, sent, authorityKeyId, verifier, loaded.known)
            val response = withTimeoutOrNull(3000L) { exchange(challenge.nonceBase64Url) } ?: return false
            val received = sample() ?: return false
            currentCoroutineContext().ensureActive()
            if (response.payload.size !in 1..PilotWithdrawalReceipt.maximumPayloadBytes ||
                response.signature.size != 64) return false
            val payload = response.payload.copyOf()
            val signature = response.signature.copyOf()
            val accepted = challenge.accept(payload, signature, received, trustedNow()) ?: return false
            if (state.value !== historical) return false
            val receipt = PilotWithdrawalReceipt.encode(payload, signature)
            currentCoroutineContext().ensureActive()
            if (!store.compareAndReplaceAuthenticated(loaded.bytes.copyOf(), receipt.copyOf())) return false
            // A cancellation or close after a durable write never publishes freshness.
            // Next session/refresh must reload the committed restrictive history.
            currentCoroutineContext().ensureActive()
            val confirmed = store.readAuthenticated() ?: return false
            if (!confirmed.contentEquals(receipt)) return false
            currentCoroutineContext().ensureActive()
            val now = trustedNow()
            val fresh = now != null && accepted.isFreshAt(now)
            return state.compareAndSet(historical, State(accepted, if (fresh) receipt else null)) && fresh
        } catch (cancelled: CancellationException) { throw cancelled }
        catch (_: Exception) { return false }
        finally { lock.unlock() }
    }

    fun close() {
        // Keep restrictive knowledge, but never reopen a closed session.
        while (true) {
            val current = state.value
            if (current.closed || state.compareAndSet(current, State(current.known, closed = true))) return
        }
    }
}
