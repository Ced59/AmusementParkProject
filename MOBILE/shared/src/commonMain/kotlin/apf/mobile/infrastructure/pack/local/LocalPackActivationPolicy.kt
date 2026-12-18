package apf.mobile.infrastructure.pack.local

/** Pure transition policy. The registry adapter must serialize this decision with
 * durable file validation and the SQLite transaction; it must never accept client evidence.
 * No filesystem, journal, storage cleanup or live rights inference in this layer. */
internal data class LocalPackActivationState(
    val parkId: String,
    val locale: String,
    val tier: String,
    val highWater: Long = 0,
    val active: LocalPackIdentity? = null,
    val previous: LocalPackIdentity? = null,
) {
    fun contains(identity: LocalPackIdentity): Boolean =
        parkId == identity.parkId && locale == identity.locale && tier == identity.tier

    fun validate() {
        require(Regex("[A-Za-z0-9][A-Za-z0-9_-]{0,95}").matches(parkId))
        require(locale in setOf("fr","en","de","es","it","nl","pl","pt") && tier == "essential")
        require(highWater in 0L..2147483647L)
        for (identity in listOfNotNull(active, previous)) {
            identity.validate()
            require(contains(identity) && identity.revisionSequence <= highWater)
        }
        require(previous == null || (active != null &&
            previous.revisionSequence < active.revisionSequence && previous.revisionId != active.revisionId))
    }
}

internal object LocalPackActivationPolicy {
    /** Candidate must already be authenticated, durable, compatible and revalidated.
     * Return null for rejected transitions; never change state on failure. */
    fun activate(state: LocalPackActivationState, candidate: LocalPackIdentity,
                 retainedHighWater: LocalPackIdentity? = null,
                 eligible: (LocalPackIdentity) -> Boolean): LocalPackActivationState? {
        state.validate()
        candidate.validate()
        // Exact reinstall after removal: candidate equals the retained high-water
        // identity supplied by the registry (never by UI) from a detached state.
        val exactReinstall = candidate.revisionSequence == state.highWater &&
            candidate == retainedHighWater && state.active == null && state.previous == null
        if (!state.contains(candidate) ||
            (candidate.revisionSequence <= state.highWater && !exactReinstall) ||
            candidate.revisionId == state.active?.revisionId ||
            candidate.revisionId == state.previous?.revisionId || !eligible(candidate)) return null
        return state.copy(highWater = candidate.revisionSequence, active = candidate,
            previous = if (exactReinstall) null else state.active?.takeIf(eligible)).also { it.validate() }
    }

    /** Recovery/rollback never imports a stale pack or lowers the anti-rollback high-water.
     * The only fallback is the retained exact previous identity after fresh validation.
     * Caller holds the reader/writer fence and commits atomically. */
    fun recover(state: LocalPackActivationState,
                eligible: (LocalPackIdentity) -> Boolean): LocalPackActivationState {
        state.validate()
        if (state.active?.let(eligible) == true) return state
        val fallback = state.previous?.takeIf(eligible)
        return state.copy(active = fallback, previous = null).also { it.validate() }
    }
}
