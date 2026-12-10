package apf.mobile.presentation.navigation

import apf.mobile.application.LocalPreferences
import apf.mobile.application.ensureAnonymousIdentity
import kotlin.test.*

class NavigationSnapshotTest {
    @Test fun restoredStateRoundTripsAndBackIsDeterministic() {
        val state = NavigationSnapshot(route = "EXPLORE", query = "Europa-Park", submitted = "Europa-Park",
            page = 2, parkId = "park-1", listIndex = 8, listOffset = 20)
        assertEquals(state, NavigationSnapshot.decode(NavigationSnapshot.encode(state)))
        val list = state.back()
        assertEquals("", list.parkId)
        assertEquals(8, list.listIndex)
        assertEquals("Europa-Park", list.query)
        assertEquals("HOME", list.back().route)
        assertEquals(state, state.navigate(Destination.VISIT))
        assertEquals(state, state.navigate(Destination.PASSPORT))
        assertEquals("ME", state.navigate(Destination.ME).route)
    }

    @Test fun malformedOrUnboundedStateFallsBackSafely() {
        assertEquals(NavigationSnapshot(), NavigationSnapshot.decode("not json"))
        assertEquals(NavigationSnapshot(), NavigationSnapshot.decode("x".repeat(4097)))
        val s = NavigationSnapshot("VISIT", "a".repeat(200), "b".repeat(200), -1, "../bad", -5, 999999).normalized()
        assertEquals("HOME", s.route)
        assertEquals(80, s.query.length)
        assertEquals(80, s.submitted.length)
        assertEquals(0, s.page)
        assertEquals("", s.parkId)
        assertEquals(0, s.listIndex)
        assertEquals(20000, s.listOffset)
    }

    @Test fun identityIsStableAndSeparateForEachLocalStore() {
        val a = FakeLocalPreferences("12345678-1234-4234-8234-123456789abc")
        val b = FakeLocalPreferences("87654321-4321-4321-8321-cba987654321")
        repeat(2) { ensureAnonymousIdentity(a) }
        ensureAnonymousIdentity(b)
        assertEquals(1, a.generations)
        assertNotEquals(a.id, b.id)
        assertNull(a.readNavigation())
        assertNull(a.readAppearance())
    }
}

private class FakeLocalPreferences(private val generated: String) : LocalPreferences {
    var id: String? = null
    var generations = 0
    override fun readAnonymousId() = id
    override fun writeAnonymousId(value: String) { id = value }
    override fun newAnonymousId(): String { generations++; return generated }
    override fun readAppearance(): String? = null
    override fun writeAppearance(value: String) {}
    override fun readNavigation(): String? = null
    override fun writeNavigation(value: String) {}
    override fun onboardingDismissed() = false
    override fun dismissOnboarding() {}
}
