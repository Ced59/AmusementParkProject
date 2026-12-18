package apf.mobile.presentation.navigation

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ParkDeepLinkCoordinatorTest {
    private val parkUrl = "https://amusement-parks.fun/fr/park/le-fleury/le-fleury"

    @Test
    fun validLinkBecomesPendingAndHidesNotice() {
        val state = ParkDeepLinkCoordinator()
        val result = state.consume(parkUrl)
        assertEquals(ParkDeepLinkResult.OpenPark("le-fleury", "fr"), result)
        assertEquals("le-fleury", state.pendingParkId)
        assertEquals(parkUrl, state.pendingRawUrl)
        assertFalse(state.noticeVisible)
    }

    @Test
    fun unsupportedLinkRaisesNoticeWithPublicHostFallbackOnly() {
        val state = ParkDeepLinkCoordinator()
        assertEquals(
            ParkDeepLinkResult.Unavailable,
            state.consume("https://amusement-parks.fun/fr/admin/panel"),
        )
        assertTrue(state.noticeVisible)
        assertEquals("https://amusement-parks.fun/fr/admin/panel", state.noticeUrl)
        assertNull(state.pendingParkId)

        val foreign = ParkDeepLinkCoordinator()
        foreign.consume("https://example.com/fr/park/le-fleury")
        assertTrue(foreign.noticeVisible)
        assertNull(foreign.noticeUrl)
    }

    @Test
    fun matchingSuccessfulDetailCompletesTheLinkSilently() {
        val state = ParkDeepLinkCoordinator()
        state.consume(parkUrl)
        assertFalse(state.onDetailResult(isData = true, loadedParkId = "le-fleury"))
        assertNull(state.pendingParkId)
        assertFalse(state.noticeVisible)
    }

    @Test
    fun failedDetailRaisesNoticeWithTheOriginalUrlSlugIncluded() {
        val state = ParkDeepLinkCoordinator()
        state.consume(parkUrl)
        assertTrue(state.onDetailResult(isData = false, loadedParkId = null))
        assertTrue(state.noticeVisible)
        assertEquals(parkUrl, state.noticeUrl)
        assertNull(state.pendingParkId)
    }

    @Test
    fun successfulDetailForAnotherParkIsNotAttributedToTheLink() {
        val state = ParkDeepLinkCoordinator()
        state.consume(parkUrl)
        assertFalse(state.onDetailResult(isData = true, loadedParkId = "walibi"))
        assertEquals("le-fleury", state.pendingParkId)
        assertFalse(state.noticeVisible)
    }

    @Test
    fun leavingTheLinkedParkAbandonsThePendingLink() {
        val state = ParkDeepLinkCoordinator()
        state.consume(parkUrl)
        state.onNavigationParkChanged("le-fleury")
        assertEquals("le-fleury", state.pendingParkId)
        state.onNavigationParkChanged("")
        assertNull(state.pendingParkId)
        assertNull(state.pendingRawUrl)
        // A late failure for the abandoned link raises nothing.
        assertFalse(state.onDetailResult(isData = false, loadedParkId = null))
        assertFalse(state.noticeVisible)
    }

    @Test
    fun unavailableLinkAbandonsThePreviouslyPendingPark() {
        val state = ParkDeepLinkCoordinator()
        state.consume(parkUrl)
        state.consume("https://amusement-parks.fun/fr/admin/panel")
        assertNull(state.pendingParkId)
        assertNull(state.pendingRawUrl)
        assertTrue(state.noticeVisible)
        assertEquals("https://amusement-parks.fun/fr/admin/panel", state.noticeUrl)
        // The abandoned park's late failure changes nothing.
        assertFalse(state.onDetailResult(isData = false, loadedParkId = null))
        assertEquals("https://amusement-parks.fun/fr/admin/panel", state.noticeUrl)
    }

    @Test
    fun dismissHidesTheNotice() {
        val state = ParkDeepLinkCoordinator()
        state.consume("https://amusement-parks.fun/fr/admin/panel")
        assertTrue(state.noticeVisible)
        state.dismissNotice()
        assertFalse(state.noticeVisible)
    }

    @Test
    fun restoredStateKeepsNoticeAndPendingMetadata() {
        // What the Saver restores after a recreation: same public state,
        // and the pending link can still complete or fail as before.
        val restored = ParkDeepLinkCoordinator(
            noticeUrl = "https://amusement-parks.fun/fr/admin/panel",
            noticeVisible = true,
            pendingParkId = "le-fleury",
            pendingRawUrl = parkUrl,
        )
        assertTrue(restored.noticeVisible)
        assertEquals("https://amusement-parks.fun/fr/admin/panel", restored.noticeUrl)
        assertEquals("le-fleury", restored.pendingParkId)
        assertTrue(restored.onDetailResult(isData = false, loadedParkId = null))
        assertEquals(parkUrl, restored.noticeUrl)
    }
}
