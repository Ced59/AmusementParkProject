package apf.mobile.domain

import kotlin.time.Instant

/**
 * One entry of the local visit journal (IMP-029 rides, generalized by
 * IMP-030 to every locally recordable experience, MOB-VIS-04/05). An
 * entry is a fact of the journal, not a counter: each intentional tap
 * creates a NEW entry with its own stable [id], while a replay of the
 * SAME gesture (recomposition, double dispatch of one tap event) carries
 * the same [gestureId] and is deduplicated by the store, so it can never
 * double-count. Two intentional taps are two entries.
 *
 * [kind] is explicit and stored: a ride, a seen show, a meal, a shop
 * visit or a service stay distinct forever, and only [VisitEntryKind.RIDE]
 * entries feed the ride counter. [itemName] is a snapshot of the signed
 * pack name at record time: the journal stays readable after the pack is
 * removed or expires, exactly like the session itself (IMP-027). The
 * entry time can be corrected afterwards (local time of the session day)
 * and the entry can be removed; both go through the store, never through
 * a silent local edit. Nothing here is serialized to a server, carries an
 * account, or claims synchronization.
 */
data class VisitJournalEntry(
    val id: String,
    val sessionId: String,
    val itemId: String,
    val itemName: String,
    val kind: VisitEntryKind,
    val occurredAtUtc: Instant,
    val gestureId: String,
) {
    fun validate() {
        require(id.matches(uuidPattern)) { "visit_entry_id" }
        require(sessionId.matches(uuidPattern)) { "visit_entry_session" }
        require(gestureId.matches(uuidPattern)) { "visit_entry_gesture" }
        require(itemId.length in 1..96 && itemId.isNotBlank()) { "visit_entry_item" }
        require(itemName.length in 1..200 && itemName.isNotBlank()) { "visit_entry_item_name" }
    }

    companion object {
        private val uuidPattern =
            Regex("[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}")
    }
}
