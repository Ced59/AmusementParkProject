package apf.mobile.domain

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.time.Instant

class VisitJournalEntryTest {
    private fun entry(kind: VisitEntryKind = VisitEntryKind.RIDE) = VisitJournalEntry(
        id = "11111111-2222-3333-4444-555555555555",
        sessionId = "11111111-2222-3333-4444-666666666666",
        itemId = "la-warotte",
        itemName = "La Warotte",
        kind = kind,
        occurredAtUtc = Instant.parse("2026-12-19T10:00:00Z"),
        gestureId = "11111111-2222-3333-4444-777777777777")

    @Test fun validEntryPassesForEveryKind() {
        VisitEntryKind.entries.forEach { entry(it).validate() }
    }

    @Test fun validationRejectsBadIdentifiers() {
        assertFailsWith<IllegalArgumentException> { entry().copy(id = "x").validate() }
        assertFailsWith<IllegalArgumentException> { entry().copy(sessionId = "x").validate() }
        assertFailsWith<IllegalArgumentException> { entry().copy(gestureId = "x").validate() }
        assertFailsWith<IllegalArgumentException> { entry().copy(itemId = "").validate() }
        assertFailsWith<IllegalArgumentException> { entry().copy(itemId = "x".repeat(97)).validate() }
        assertFailsWith<IllegalArgumentException> { entry().copy(itemName = " ").validate() }
        assertFailsWith<IllegalArgumentException> { entry().copy(itemName = "x".repeat(201)).validate() }
    }

    @Test fun packCategoriesMapToExplicitKindsAndUnknownIsRefused() {
        // The matched values are the REAL pack contract identifiers
        // (items-records-v1.schema.json): only an attraction becomes a
        // ride — a meal, a show, a shop visit or a service NEVER converts
        // into a ride (MOB-VIS-04).
        assertEquals(VisitEntryKind.RIDE, VisitEntryKind.fromPackCategory("Attraction"))
        assertEquals(VisitEntryKind.SHOW, VisitEntryKind.fromPackCategory("Show"))
        assertEquals(VisitEntryKind.MEAL, VisitEntryKind.fromPackCategory("Restaurant"))
        assertEquals(VisitEntryKind.SHOP, VisitEntryKind.fromPackCategory("Shop"))
        assertEquals(VisitEntryKind.SERVICE, VisitEntryKind.fromPackCategory("Service"))
        // The other contract categories are not recordable locally.
        assertNull(VisitEntryKind.fromPackCategory("Hotel"))
        assertNull(VisitEntryKind.fromPackCategory("Animal"))
        assertNull(VisitEntryKind.fromPackCategory("Transport"))
        assertNull(VisitEntryKind.fromPackCategory("Other"))
        // Display labels are NOT pack identifiers: mapping them made
        // shows and shops unreachable for valid packs (IMP-030 review).
        assertNull(VisitEntryKind.fromPackCategory("Spectacle"))
        assertNull(VisitEntryKind.fromPackCategory("Boutique"))
        assertNull(VisitEntryKind.fromPackCategory("Parking"))
        assertNull(VisitEntryKind.fromPackCategory(""))
        assertNull(VisitEntryKind.fromPackCategory("attraction"))
    }

    @Test fun kindStoredRoundTrip() {
        VisitEntryKind.entries.forEach {
            assertEquals(it, VisitEntryKind.fromStored(it.stored))
        }
        assertNull(VisitEntryKind.fromStored("note"))
        assertNull(VisitEntryKind.fromStored(null))
    }

    @Test fun localTimeConversionRoundTrips() {
        // 09:00 UTC at +01:00 is 10:00 local; correcting to 14:30 local is
        // 13:30 UTC of the same local day (IMP-030, MOB-VIS-05).
        val instant = Instant.parse("2026-12-19T09:00:00Z")
        assertEquals("10:00", VisitLocalDate.timeOfDay(instant, 60))
        assertEquals("2026-12-19", VisitLocalDate.of(instant, 60))
        assertEquals(Instant.parse("2026-12-19T13:30:00Z"),
            VisitLocalDate.atTimeOfDay("2026-12-19", 14, 30, 60))
        // West of Greenwich: 09:00 UTC at -05:00 is 04:00 local.
        assertEquals("04:00", VisitLocalDate.timeOfDay(instant, -300))
        assertEquals(instant, VisitLocalDate.atTimeOfDay("2026-12-19", 4, 0, -300))
        // epochDaysOf is the exact inverse of fromEpochDays.
        assertEquals("2026-12-19", VisitLocalDate.fromEpochDays(VisitLocalDate.epochDaysOf("2026-12-19")))
        assertEquals("1970-01-01", VisitLocalDate.fromEpochDays(VisitLocalDate.epochDaysOf("1970-01-01")))
        assertEquals("2024-02-29", VisitLocalDate.fromEpochDays(VisitLocalDate.epochDaysOf("2024-02-29")))
    }
}
