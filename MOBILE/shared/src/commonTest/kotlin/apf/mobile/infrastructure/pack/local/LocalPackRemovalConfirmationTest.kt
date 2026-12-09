package apf.mobile.infrastructure.pack.local

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class LocalPackRemovalConfirmationTest {
    private val first = LocalPackIdentity("fixture-park", "r1", 1, "fr", "essential",
        "a".repeat(64), "2027-01-01T00:00:00Z")
    private val state = LocalPackActivationState("fixture-park", "fr", "essential", 1, first)

    @Test fun tokenIsOneShotAndWrongTokenAlsoInvalidates() {
        var count = 0
        val confirmation = LocalPackRemovalConfirmation { "token-${++count}" }
        val firstToken = confirmation.issue(state)
        assertEquals(state, confirmation.consume(firstToken))
        assertNull(confirmation.consume(firstToken))
        val next = confirmation.issue(state)
        assertNull(confirmation.consume("wrong"))
        assertNull(confirmation.consume(next))
    }

    @Test fun newPreviewAndCancelInvalidatePriorConfirmation() {
        var count = 0
        val confirmation = LocalPackRemovalConfirmation { "token-${++count}" }
        val old = confirmation.issue(state)
        val newer = state.copy(highWater = 2,
            active = first.copy(revisionId = "r2", revisionSequence = 2), previous = first)
        confirmation.issue(newer)
        assertNull(confirmation.consume(old))
        val token = confirmation.issue(newer)
        assertEquals(newer, confirmation.consume(token))
        val cancelled = confirmation.issue(state)
        confirmation.cancel()
        assertNull(confirmation.consume(cancelled))
    }
}
