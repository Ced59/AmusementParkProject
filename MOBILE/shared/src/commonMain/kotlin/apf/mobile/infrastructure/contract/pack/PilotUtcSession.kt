package apf.mobile.infrastructure.contract.pack

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

internal data class PilotUtcResponse(val payload: ByteArray, val signature: ByteArray)

/**
 * UTC session for one independently approved authority. The injected transport,
 * cryptographic nonce source and verifier are provisioned independently.
 * No I/O from now(), no wall-clock fallback. Optional authenticated native receipt
 * storage is restricted to the same boot; otherwise the anchor is memory-only.
 *
 * Explicit refresh invalidates the previous anchor and durable receipt before
 * sending. Failure, timeout, cancellation and late completion after close fail
 * closed. Restore is local-only, one-shot, and never attempted after refresh.
 */
internal class PilotUtcSession(
    private val authorityKeyId: String,
    private val verifier: PackSignatureVerifier,
    private val maximumAgeMillis: Long,
    private val nonce: () -> ByteArray,
    private val sample: () -> PilotMonotonicSample?,
    private val store: PilotUtcReceiptStore? = null,
    private val exchange: suspend (String) -> PilotUtcResponse?,
) {
    private class State(val clock: PilotAnchoredClock? = null, val closed: Boolean = false)
    private val state = MutableStateFlow(State())
    private val refreshLock = Mutex()
    private var restoreAttempted = false // accessed only under refreshLock

    init {
        require(maximumAgeMillis in 1L..86_400_000L)
        require(Regex("[A-Za-z0-9][A-Za-z0-9_-]{0,95}").matches(authorityKeyId))
    }

    fun now(): PilotTrustedTime? {
        val current = state.value
        val time = try { current.clock?.now() } catch (_: Exception) { null }
        return if (state.value === current) time else null
    }

    suspend fun restore(): Boolean {
        if (!refreshLock.tryLock()) return false
        try {
            val current = state.value
            if (current.closed) return false
            if (restoreAttempted || current.clock != null) return now() != null
            restoreAttempted = true
            val bytes = store?.readAuthenticated() ?: return false
            currentCoroutineContext().ensureActive()
            val clock = PilotUtcReceipt.restoreAuthenticated(bytes, authorityKeyId, verifier,
                maximumAgeMillis, sample) ?: return false
            currentCoroutineContext().ensureActive()
            return state.compareAndSet(current, State(clock))
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            return false
        } finally { refreshLock.unlock() }
    }

    suspend fun refresh(): Boolean {
        if (!refreshLock.tryLock()) return false
        val attempt = State()
        var storageTouched = false
        var published = false
        try {
            val previous = state.value
            if (previous.closed || !state.compareAndSet(previous, attempt)) return false
            restoreAttempted = true
            if (store != null) {
                storageTouched = true
                store.clear()
            }
            currentCoroutineContext().ensureActive()
            val freshNonce = nonce().copyOf()
            val sent = sample() ?: return false
            val challenge = PilotUtcChallenge(freshNonce, sent, authorityKeyId, verifier)
            val response = withTimeoutOrNull(3000L) { exchange(challenge.nonceBase64Url) }
                ?: return false
            val received = sample() ?: return false
            currentCoroutineContext().ensureActive()
            val snapshot = PilotUtcResponse(response.payload.copyOf(), response.signature.copyOf())
            val clock = challenge.accept(snapshot.payload, snapshot.signature, received,
                maximumAgeMillis, sample) ?: return false
            if (clock.now() == null) return false
            store?.save(PilotUtcReceipt.encode(freshNonce, sent, received, snapshot))
            currentCoroutineContext().ensureActive()
            published = state.compareAndSet(attempt, State(clock))
            return published
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            return false
        } finally {
            // A cancellation during persistence must not leave a newly saved
            // receipt for an operation that did not publish an in-memory anchor.
            try {
                if (storageTouched && !published) withContext(NonCancellable) {
                    try { store?.clear() } catch (_: Exception) { /* unavailable; never publish */ }
                }
            } finally {
                state.compareAndSet(attempt, State())
                refreshLock.unlock()
            }
        }
    }

    fun close() {
        // Close is a lifecycle event, not revocation of a verified durable receipt.
        state.value = State(closed = true)
    }
}
