package apf.mobile.domain

import kotlin.time.Instant

/**
 * One ride occurrence recorded during a local visit session (IMP-029,
 * MOB-VIS-03). An occurrence is a fact of the journal, not a counter: each
 * intentional tap creates a NEW occurrence with its own stable [id], while
 * a replay of the SAME gesture (recomposition, double dispatch of one tap
 * event) carries the same [gestureId] and is deduplicated by the store, so
 * it can never double-count. Two intentional taps are two occurrences.
 *
 * [itemName] is a snapshot of the signed pack name at record time: the
 * journal stays readable after the pack is removed or expires, exactly
 * like the session itself (IMP-027). Nothing here is serialized to a
 * server, carries an account, or claims synchronization.
 */
data class VisitRide(
    val id: String,
    val sessionId: String,
    val itemId: String,
    val itemName: String,
    val occurredAtUtc: Instant,
    val gestureId: String,
) {
    fun validate() {
        require(id.matches(uuidPattern)) { "visit_ride_id" }
        require(sessionId.matches(uuidPattern)) { "visit_ride_session" }
        require(gestureId.matches(uuidPattern)) { "visit_ride_gesture" }
        require(itemId.length in 1..96 && itemId.isNotBlank()) { "visit_ride_item" }
        require(itemName.length in 1..200 && itemName.isNotBlank()) { "visit_ride_item_name" }
    }

    companion object {
        private val uuidPattern =
            Regex("[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}")
    }
}
