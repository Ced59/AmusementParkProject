package apf.mobile.infrastructure.pack.local

/** In-memory one-shot capability, used under the registry fence. A process restart,
 * a new preview or any cancellation invalidates the previous confirmation. */
internal class LocalPackRemovalConfirmation(private val newToken: () -> String) {
    private var pending: Pair<String, LocalPackActivationState>? = null

    fun issue(state: LocalPackActivationState): String {
        state.validate()
        require(state.active != null || state.previous != null)
        val token = newToken()
        require(token.isNotBlank())
        pending = token to state
        return token
    }

    fun consume(token: String?): LocalPackActivationState? {
        val value = pending
        pending = null
        if (value == null || token != value.first) return null
        return value.second
    }

    fun cancel() { pending = null }
}
