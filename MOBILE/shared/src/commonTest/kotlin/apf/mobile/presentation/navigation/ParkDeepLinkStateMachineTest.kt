package apf.mobile.presentation.navigation

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ParkDeepLinkStateMachineTest {
    private val parkUrl = "https://amusement-parks.fun/fr/park/le-fleury/le-fleury"

    @Test
    fun validLinkBecomesPendingAndHidesNotice() {
        val (state, result) = ParkDeepLinkStateMachine.consume(ParkDeepLinkUiState(), parkUrl)
        assertEquals(ParkDeepLinkResult.OpenPark("le-fleury", "fr"), result)
        assertEquals("le-fleury", state.pendingParkId)
        assertEquals(parkUrl, state.pendingRawUrl)
        assertFalse(state.noticeVisible)
    }

    @Test
    fun unsupportedLinkRaisesNoticeWithPublicHostFallbackOnly() {
        val (state, result) = ParkDeepLinkStateMachine.consume(
            ParkDeepLinkUiState(), "https://amusement-parks.fun/fr/admin/panel",
        )
        assertEquals(ParkDeepLinkResult.Unavailable, result)
        assertTrue(state.noticeVisible)
        assertEquals("https://amusement-parks.fun/fr/admin/panel", state.noticeUrl)
        assertNull(state.pendingParkId)

        val (foreign, _) = ParkDeepLinkStateMachine.consume(
            ParkDeepLinkUiState(), "https://example.com/fr/park/le-fleury",
        )
        assertTrue(foreign.noticeVisible)
        assertNull(foreign.noticeUrl)
    }

    @Test
    fun matchingSuccessfulDetailCompletesTheLinkSilently() {
        val (pending, _) = ParkDeepLinkStateMachine.consume(ParkDeepLinkUiState(), parkUrl)
        val (state, raise) = ParkDeepLinkStateMachine.onDetailResult(pending, isData = true, loadedParkId = "le-fleury")
        assertFalse(raise)
        assertNull(state.pendingParkId)
        assertFalse(state.noticeVisible)
    }

    @Test
    fun failedDetailRaisesNoticeWithTheOriginalUrlSlugIncluded() {
        val (pending, _) = ParkDeepLinkStateMachine.consume(ParkDeepLinkUiState(), parkUrl)
        val (state, raise) = ParkDeepLinkStateMachine.onDetailResult(pending, isData = false, loadedParkId = null)
        assertTrue(raise)
        assertTrue(state.noticeVisible)
        assertEquals(parkUrl, state.noticeUrl)
        assertNull(state.pendingParkId)
    }

    @Test
    fun successfulDetailForAnotherParkIsNotAttributedToTheLink() {
        val (pending, _) = ParkDeepLinkStateMachine.consume(ParkDeepLinkUiState(), parkUrl)
        val (state, raise) = ParkDeepLinkStateMachine.onDetailResult(pending, isData = true, loadedParkId = "walibi")
        assertFalse(raise)
        assertEquals("le-fleury", state.pendingParkId)
        assertFalse(state.noticeVisible)
    }

    @Test
    fun leavingTheLinkedParkAbandonsThePendingLink() {
        val (pending, _) = ParkDeepLinkStateMachine.consume(ParkDeepLinkUiState(), parkUrl)
        val stayed = ParkDeepLinkStateMachine.onNavigationParkChanged(pending, "le-fleury")
        assertEquals("le-fleury", stayed.pendingParkId)
        val left = ParkDeepLinkStateMachine.onNavigationParkChanged(pending, "")
        assertNull(left.pendingParkId)
        assertNull(left.pendingRawUrl)
        // A late failure for the abandoned link raises nothing.
        val (state, raise) = ParkDeepLinkStateMachine.onDetailResult(left, isData = false, loadedParkId = null)
        assertFalse(raise)
        assertFalse(state.noticeVisible)
    }

    @Test
    fun unavailableLinkAbandonsThePreviouslyPendingPark() {
        val (pending, _) = ParkDeepLinkStateMachine.consume(ParkDeepLinkUiState(), parkUrl)
        val (state, _) = ParkDeepLinkStateMachine.consume(pending, "https://amusement-parks.fun/fr/admin/panel")
        assertNull(state.pendingParkId)
        assertNull(state.pendingRawUrl)
        assertTrue(state.noticeVisible)
        assertEquals("https://amusement-parks.fun/fr/admin/panel", state.noticeUrl)
        // The abandoned park's late failure changes nothing.
        val (after, raise) = ParkDeepLinkStateMachine.onDetailResult(state, isData = false, loadedParkId = null)
        assertFalse(raise)
        assertEquals("https://amusement-parks.fun/fr/admin/panel", after.noticeUrl)
    }

    @Test
    fun dismissHidesTheNotice() {
        val (state, _) = ParkDeepLinkStateMachine.consume(
            ParkDeepLinkUiState(), "https://amusement-parks.fun/fr/admin/panel",
        )
        assertTrue(state.noticeVisible)
        assertFalse(ParkDeepLinkStateMachine.dismissNotice(state).noticeVisible)
    }

    @Test
    fun restoredSnapshotKeepsNoticeAndPendingMetadata() {
        // What rememberSaveable restores after a recreation: the same
        // snapshot, and the pending link can still complete or fail.
        val restored = ParkDeepLinkUiState(
            noticeUrl = "https://amusement-parks.fun/fr/admin/panel",
            noticeVisible = true,
            pendingParkId = "le-fleury",
            pendingRawUrl = parkUrl,
        )
        assertTrue(restored.noticeVisible)
        assertEquals("le-fleury", restored.pendingParkId)
        val (state, raise) = ParkDeepLinkStateMachine.onDetailResult(restored, isData = false, loadedParkId = null)
        assertTrue(raise)
        assertEquals(parkUrl, state.noticeUrl)
    }
}
