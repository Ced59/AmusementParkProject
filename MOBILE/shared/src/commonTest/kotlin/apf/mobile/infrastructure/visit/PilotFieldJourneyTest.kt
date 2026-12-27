package apf.mobile.infrastructure.visit

import apf.mobile.application.CatalogResult
import apf.mobile.application.VisitClock
import apf.mobile.application.VisitCorrectionResult
import apf.mobile.domain.VisitEntryKind
import apf.mobile.domain.VisitJournalEntry
import apf.mobile.domain.VisitRecap
import apf.mobile.domain.VisitSessionState
import apf.mobile.domain.VisitTarget
import apf.mobile.infrastructure.pack.local.LocalPackCatalog
import apf.mobile.infrastructure.pack.local.LocalPackItem
import apf.mobile.infrastructure.pack.local.LocalPackZone
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant

/**
 * IMP-033 — the complete pilot field journey, proven end to end without
 * a device: an installed pack catalogue (as decoded from a verified
 * pack) supplies the places, their pack categories decide the journal
 * kinds exactly as the local catalogue does, and one visit runs through
 * rides, a show, a meal, pause/resume, a time correction, an entry
 * removal, a process death (new port over the same durable database),
 * the finish, the recap, the read-only carnet and a reopening — with
 * the journal and the counters agreeing at every step. What only a
 * real device can prove (TalkBack, the eight languages on screen, GPS
 * and airplane mode in the field) is NOT claimed here: it is the
 * physical recipe grid of the lot (14-imp-033-grille-recette-physique).
 */
class PilotFieldJourneyTest {
    private class FakeClock(
        var instant: Instant = Instant.parse("2026-12-19T09:00:00Z"),
    ) : VisitClock {
        override fun now(): Instant = instant
        override fun timeZoneId(): String = "Europe/Paris"
        override fun utcOffsetMinutesAt(instant: Instant): Int = 60
    }

    private var sequence = 0
    private fun newId(): String = "11111111-2222-3333-4444-" + (++sequence).toString().padStart(12, '0')

    // Gesture IDs are UUID-shaped in production and the domain
    // validates that format (same convention as the other visit tests).
    private var gestureSequence = 0
    private fun newGesture(): String =
        "22222222-3333-4444-5555-" + (++gestureSequence).toString().padStart(12, '0')

    private fun port(db: FakeVisitSqliteConnection, clock: VisitClock) =
        SqliteVisitSessions(SqliteVisitSessionStore(db), clock, ::newId, "le-fleury")

    /** The installed pack, reduced to what the journey consumes: its
     * items and their pack categories. One category is deliberately
     * unmapped — the local catalogue offers no recording action for it. */
    private val pack = LocalPackCatalog(
        "le-fleury", "Le Fleury",
        listOf(LocalPackZone("z1", "Zone 1", 1)),
        listOf(
            LocalPackItem("rhaegal", "Rhaegal", "z1", "Attraction", "RollerCoaster"),
            LocalPackItem("spectacle", "Spectacle du château", "z1", "Show", "Show"),
            LocalPackItem("le-bar", "Le Bar", "z1", "Restaurant", "Restaurant"),
            LocalPackItem("boutique", "Boutique souvenirs", "z1", "Shop", "Shop"),
            LocalPackItem("premiers-secours", "Premiers secours", "z1", "Service", "Service"),
            LocalPackItem("mystere", "Expérience mystère", "z1", "Experience", "Experience"),
        ),
        emptyList(),
    )

    private fun packItem(id: String): LocalPackItem = pack.items.single { it.id == id }

    /** Records [item] through the same category mapping the local
     * catalogue applies before offering its recording action. */
    private suspend fun recordFromPack(
        sessions: SqliteVisitSessions, sessionId: String, item: LocalPackItem, gestureId: String,
    ): CatalogResult<VisitJournalEntry> {
        val kind = VisitEntryKind.fromPackCategory(item.category)
            ?: error("unmapped_category")
        return sessions.recordEntry(sessionId, item.id, item.name, kind, gestureId)
    }

    @Test fun packCategoriesDriveTheJournalKindsAndUnmappedOnesOfferNothing() {
        assertEquals(VisitEntryKind.RIDE, VisitEntryKind.fromPackCategory("Attraction"))
        assertEquals(VisitEntryKind.SHOW, VisitEntryKind.fromPackCategory("Show"))
        assertEquals(VisitEntryKind.MEAL, VisitEntryKind.fromPackCategory("Restaurant"))
        assertEquals(VisitEntryKind.SHOP, VisitEntryKind.fromPackCategory("Shop"))
        assertEquals(VisitEntryKind.SERVICE, VisitEntryKind.fromPackCategory("Service"))
        // An unmapped pack category maps to no kind: no recording
        // action exists for it, so it can never enter the journal
        // disguised as another kind.
        assertNull(VisitEntryKind.fromPackCategory(packItem("mystere").category))
        assertNull(VisitEntryKind.fromPackCategory(""))
    }

    @Test fun completeFieldJourneyFromPackToReopenedCarnet() = runTest {
        val db = FakeVisitSqliteConnection()
        val clock = FakeClock()
        val sessions = port(db, clock)

        // Start of the visit from the installed pack's park.
        val session = (sessions.start(VisitTarget.park(pack.parkId)) as CatalogResult.Data).value
        assertEquals(VisitSessionState.ACTIVE, session.state)
        assertEquals(Instant.parse("2026-12-19T09:00:00Z"), session.startedAtUtc)

        // Morning: two rides on the same attraction (two intentional
        // gestures), one show. A replayed gesture is the same tap,
        // never a second entry.
        val rideGesture = newGesture()
        val ride1 = (recordFromPack(sessions, session.id, packItem("rhaegal"), rideGesture)
            as CatalogResult.Data).value
        clock.instant = Instant.parse("2026-12-19T09:20:00Z")
        recordFromPack(sessions, session.id, packItem("rhaegal"), newGesture())
        clock.instant = Instant.parse("2026-12-19T09:40:00Z")
        recordFromPack(sessions, session.id, packItem("spectacle"), newGesture())
        val replayed = (recordFromPack(sessions, session.id, packItem("rhaegal"), rideGesture)
            as CatalogResult.Data).value
        assertEquals(ride1.id, replayed.id)
        assertEquals(3, (sessions.entries(session.id) as CatalogResult.Data).value.size)

        // Pause: nothing records while paused; resume reopens recording.
        sessions.pause(session.id)
        assertEquals(
            CatalogResult.InvalidResponse,
            recordFromPack(sessions, session.id, packItem("le-bar"), newGesture()))
        sessions.resume(session.id)

        // Lunch, then its time is corrected to when it really happened
        // (10:50 local = 09:50Z); a correction into the future refuses.
        clock.instant = Instant.parse("2026-12-19T10:00:00Z")
        val meal = (recordFromPack(sessions, session.id, packItem("le-bar"), newGesture())
            as CatalogResult.Data).value
        val corrected = sessions.correctEntryTime(meal.id, 10, 50)
        assertTrue(corrected is VisitCorrectionResult.Corrected)
        assertEquals(Instant.parse("2026-12-19T09:50:00Z"), corrected.entry.occurredAtUtc)
        assertEquals(VisitCorrectionResult.InFuture, sessions.correctEntryTime(ride1.id, 23, 59))

        // A shop entry recorded then removed: the journal returns to
        // exactly the four kept entries, in chronological order.
        val shop = (recordFromPack(sessions, session.id, packItem("boutique"), newGesture())
            as CatalogResult.Data).value
        sessions.removeEntry(shop.id)
        val beforeReboot = (sessions.entries(session.id) as CatalogResult.Data).value
        assertEquals(
            listOf("rhaegal", "rhaegal", "spectacle", "le-bar"),
            beforeReboot.map { it.itemId })
        assertEquals(
            listOf(VisitEntryKind.RIDE, VisitEntryKind.RIDE, VisitEntryKind.SHOW, VisitEntryKind.MEAL),
            beforeReboot.map { it.kind })

        // Process death / device reboot: a brand new port over the same
        // durable database restores the open visit and its journal
        // exactly — no loss, no duplication.
        val revived = port(db, clock)
        val restored = (revived.current() as CatalogResult.Data).value
        assertEquals(session.id, restored?.id)
        assertEquals(VisitSessionState.ACTIVE, restored?.state)
        assertEquals(beforeReboot, (revived.entries(session.id) as CatalogResult.Data).value)

        // Explicit finish: the recap reads exactly the stored journal,
        // and the finished journal is closed to correction.
        clock.instant = Instant.parse("2026-12-19T11:30:00Z")
        val finished = (revived.finish(session.id) as CatalogResult.Data).value
        assertEquals(VisitSessionState.FINISHED, finished.state)
        assertEquals(
            VisitCorrectionResult.Refused, revived.correctEntryTime(ride1.id, 10, 5))
        val recap = VisitRecap.of(finished, (revived.entries(session.id) as CatalogResult.Data).value)
        assertEquals(4, recap.totalEntries)
        assertEquals(2, recap.rideCount)
        assertEquals(1, recap.countsByKind[VisitEntryKind.SHOW])
        assertEquals(1, recap.countsByKind[VisitEntryKind.MEAL])
        assertEquals(3, recap.distinctItems)
        assertEquals(2.hours + 30.minutes, recap.duration)

        // The carnet lists the finished visit, journal readable.
        val carnet = (revived.finishedSessions() as CatalogResult.Data).value
        assertEquals(listOf(session.id), carnet.map { it.id })

        // Reopening returns the SAME visit: same ID, original start,
        // journal intact and editable again; a service never becomes
        // a ride.
        val reopened = (revived.reopen(session.id) as CatalogResult.Data).value
        assertEquals(session.id, reopened.id)
        assertEquals(VisitSessionState.ACTIVE, reopened.state)
        assertEquals(session.startedAtUtc, reopened.startedAtUtc)
        assertNull(reopened.finishedAtUtc)
        clock.instant = Instant.parse("2026-12-19T11:45:00Z")
        recordFromPack(revived, session.id, packItem("premiers-secours"), newGesture())
        clock.instant = Instant.parse("2026-12-19T12:00:00Z")
        val finishedAgain = (revived.finish(session.id) as CatalogResult.Data).value
        val recap2 = VisitRecap.of(
            finishedAgain, (revived.entries(session.id) as CatalogResult.Data).value)
        assertEquals(5, recap2.totalEntries)
        assertEquals(2, recap2.rideCount)
        assertEquals(1, recap2.countsByKind[VisitEntryKind.SERVICE])
        assertEquals(4, recap2.distinctItems)
        assertEquals(3.hours, recap2.duration)
    }
}
