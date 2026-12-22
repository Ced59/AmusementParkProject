package apf.mobile.domain

import kotlin.test.Test
import kotlin.test.assertFailsWith
import kotlin.time.Instant

class VisitRideTest {
    private fun ride() = VisitRide(
        id = "11111111-2222-3333-4444-555555555555",
        sessionId = "11111111-2222-3333-4444-666666666666",
        itemId = "la-warotte",
        itemName = "La Warotte",
        occurredAtUtc = Instant.parse("2026-12-19T10:00:00Z"),
        gestureId = "11111111-2222-3333-4444-777777777777")

    @Test fun validRidePasses() {
        ride().validate()
    }

    @Test fun validationRejectsBadIdentifiers() {
        assertFailsWith<IllegalArgumentException> { ride().copy(id = "x").validate() }
        assertFailsWith<IllegalArgumentException> { ride().copy(sessionId = "x").validate() }
        assertFailsWith<IllegalArgumentException> { ride().copy(gestureId = "x").validate() }
        assertFailsWith<IllegalArgumentException> { ride().copy(itemId = "").validate() }
        assertFailsWith<IllegalArgumentException> { ride().copy(itemId = "x".repeat(97)).validate() }
        assertFailsWith<IllegalArgumentException> { ride().copy(itemName = " ").validate() }
        assertFailsWith<IllegalArgumentException> { ride().copy(itemName = "x".repeat(201)).validate() }
    }
}
