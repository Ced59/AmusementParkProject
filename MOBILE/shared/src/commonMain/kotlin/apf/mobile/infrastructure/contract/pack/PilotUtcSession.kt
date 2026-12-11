package apf.mobile.infrastructure.contract.pack

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.withTimeoutOrNull

internal data class PilotUtcResponse(val payload: ByteArray, val signature: ByteArray)

/**
 * In-memory UTC session for one independently approved authority. The injected
 * transport, cryptographic nonce source and verifier must be provisioned by
 * the Dev host, independently of the pack server. No I/O from now(), no wall
 * clock fallback, and no anchor persistence or reuse after close.
 *
 * Refresh is an explicit action. Starting it invalidates the previous anchor;
 * failure, timeout, cancellation and late completion after close fail closed.
 * A competing refresh is rejected without disturbing the current operation.
 */
internal class PilotUtcSession(
    private val authorityKeyId: String,
    private val verifier: PackSignatureVerifier,
    private val maximumAgeMillis: Long,
    private val nonce: () -> ByteArray,
    private val sample: () -> PilotMonotonicSample?,
    private val exchange: suspend (String) -> PilotUtcResponse?,
) {
    private class State(val clock: PilotAnchoredClock? = null, val closed: Boolean = false)
    private val state = MutableStateFlow(State())
    private val refreshLock = Mutex()

    init {
        require(maximumAgeMillis in 1L..86_400_000L)
        require(Regex("[A-Za-z0-9][A-Za-z0-9_-]{0,95}").matches(authorityKeyId))
    }

    fun now(): PilotTrustedTime? {
        val current = state.value
        val time = try { current.clock?.now() } catch (_: Exception) { null }
        return if (state.value === current) time else null
    }

    suspend fun refresh(): Boolean {
        if (!refreshLock.tryLock()) return false
        val attempt = State()
        try {
            val previous = state.value
            if (previous.closed || !state.compareAndSet(previous, attempt)) return false
            currentCoroutineContext().ensureActive()
            val freshNonce = nonce().copyOf()
            val sent = sample() ?: return false
            val challenge = PilotUtcChallenge(freshNonce, sent, authorityKeyId, verifier)
            val response = withTimeoutOrNull(3000L) { exchange(challenge.nonceBase64Url) }
                ?: return false
            val received = sample() ?: return false
            currentCoroutineContext().ensureActive()
            val clock = challenge.accept(response.payload, response.signature, received,
                maximumAgeMillis, sample) ?: return false
            if (clock.now() == null) return false
            currentCoroutineContext().ensureActive()
            return state.compareAndSet(attempt, State(clock))
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            return false
        } finally {
            // Do not overwrite a successful publication or a concurrent close.
            state.compareAndSet(attempt, State())
            refreshLock.unlock()
        }
    }

    fun close() {
        state.value = State(closed = true)
    }
}
