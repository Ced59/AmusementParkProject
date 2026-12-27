package apf.mobile.domain

import kotlin.time.Duration

/**
 * End-of-visit recap of one FINISHED session (IMP-031, MOB-VIS-07):
 * a pure, exact reading of the stored session and its committed journal
 * entries — counts per entry kind (rides always distinct from the other
 * kinds, MOB-VIS-04), the number of distinct items visited, the
 * chronological timeline itself, and the visit duration ONLY when it is
 * actually known.
 *
 * The duration is the span between the real start stamp and the real
 * finish stamp of the session. It is null whenever either stamp is
 * missing or the session is not finished: an absent duration is never
 * invented, estimated or replaced by an activity or waiting time
 * (MOB-VIS-07 — presence duration, activity duration and waiting time
 * are different things, and only the first is ever shown, labelled as
 * the visit duration).
 */
data class VisitRecap(
    val session: VisitSession,
    val entries: List<VisitJournalEntry>,
    val countsByKind: Map<VisitEntryKind, Int>,
    val distinctItems: Int,
    val duration: Duration?,
) {
    /** Total committed entries of the recap (all kinds). */
    val totalEntries: Int get() = entries.size

    /** Recorded rides of the recap: only kind RIDE ever counts. */
    val rideCount: Int get() = countsByKind[VisitEntryKind.RIDE] ?: 0

    companion object {
        /** Builds the recap of [session] from its committed [entries].
         * The timeline is the entries as stored, chronological; the
         * counts and the distinct-item count are derived from exactly
         * that list, so the recap can never disagree with the journal. */
        fun of(session: VisitSession, entries: List<VisitJournalEntry>): VisitRecap {
            val started = session.startedAtUtc
            val finished = session.finishedAtUtc
            return VisitRecap(
                session = session,
                entries = entries,
                countsByKind = entries.groupingBy { it.kind }.eachCount(),
                distinctItems = entries.map { it.itemId }.distinct().size,
                duration = if (session.state == VisitSessionState.FINISHED &&
                    started != null && finished != null && finished >= started) {
                    finished - started
                } else {
                    null
                },
            )
        }
    }
}
