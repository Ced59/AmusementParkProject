package apf.mobile.domain

import kotlin.time.Instant

/** Lifecycle of a local visit session (IMP-027). FINISHED is terminal:
 * reopening a finished session is IMP-031 territory, never a transition here. */
enum class VisitSessionState {
    DRAFT, ACTIVE, PAUSED, FINISHED;

    fun canTransitionTo(next: VisitSessionState): Boolean = when (this) {
        DRAFT -> next == ACTIVE
        ACTIVE -> next == PAUSED || next == FINISHED
        PAUSED -> next == ACTIVE || next == FINISHED
        FINISHED -> false
    }

    companion object {
        fun fromStored(value: String?): VisitSessionState? = entries.firstOrNull { it.name.lowercase() == value }
    }

    val stored: String get() = name.lowercase()
}

/** Typed target of a session: a kind and an ID from a verified local source.
 * The link is by type/ID only and its support state is known to the caller;
 * a GPS position is never a target and never proof of a visit. */
data class VisitTarget(val kind: String, val id: String) {
    fun validate() {
        require(kind == KIND_PARK) { "visit_target_kind" }
        require(id.length in 1..96 && id.isNotBlank()) { "visit_target_id" }
    }

    companion object {
        const val KIND_PARK = "park"
        fun park(id: String): VisitTarget = VisitTarget(KIND_PARK, id).also { it.validate() }
    }
}

/**
 * One local visit session, contract `apf-local-visit-v1`. This contract is
 * strictly local and distinct from any future PASS contract: nothing here is
 * serialized to a server, carries an account, or claims synchronization.
 * [localDate] and [timeZoneId] are a snapshot taken at creation from the
 * injected clock; a later day or time-zone change never rewrites them.
 */
data class VisitSession(
    val id: String,
    val target: VisitTarget,
    val state: VisitSessionState,
    val localDate: String,
    val timeZoneId: String,
    val createdAtUtc: Instant,
    val updatedAtUtc: Instant,
    val startedAtUtc: Instant? = null,
    val finishedAtUtc: Instant? = null,
) {
    fun validate() {
        require(id.matches(sessionIdPattern)) { "visit_id" }
        target.validate()
        require(localDate.matches(localDatePattern)) { "visit_local_date" }
        require(timeZoneId.length in 1..64 && timeZoneId.isNotBlank()) { "visit_time_zone" }
        require(updatedAtUtc >= createdAtUtc) { "visit_timestamps" }
        when (state) {
            VisitSessionState.DRAFT -> require(startedAtUtc == null && finishedAtUtc == null) { "visit_draft_times" }
            VisitSessionState.ACTIVE, VisitSessionState.PAUSED -> {
                require(startedAtUtc != null && finishedAtUtc == null) { "visit_open_times" }
            }
            VisitSessionState.FINISHED -> require(startedAtUtc != null && finishedAtUtc != null) { "visit_finished_times" }
        }
    }

    /** Validated transition; returns the next value or null when refused. */
    fun transitionTo(next: VisitSessionState, at: Instant): VisitSession? {
        if (!state.canTransitionTo(next) || at < updatedAtUtc) return null
        return copy(
            state = next,
            updatedAtUtc = at,
            startedAtUtc = if (next == VisitSessionState.ACTIVE && startedAtUtc == null) at else startedAtUtc,
            finishedAtUtc = if (next == VisitSessionState.FINISHED) at else finishedAtUtc,
        ).also { it.validate() }
    }

    companion object {
        private val sessionIdPattern =
            Regex("[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}")
        private val localDatePattern = Regex("[0-9]{4}-[0-9]{2}-[0-9]{2}")
    }
}
