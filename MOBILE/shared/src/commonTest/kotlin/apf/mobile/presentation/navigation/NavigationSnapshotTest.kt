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

    @Test fun deepDetailScrollPositionSurvivesNormalization() {
        // IMP-037: the extended park page (a month of days, offers,
        // paginated items) scrolls far past the original ten-row bound.
        val state = NavigationSnapshot(route = "EXPLORE", page = 1, parkId = "park-1",
            detailIndex = 87, detailOffset = 120)
        val restored = NavigationSnapshot.decode(NavigationSnapshot.encode(state))
        assertEquals(87, restored.detailIndex)
        assertEquals(120, restored.detailOffset)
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

    @Test fun explorerStateRoundTripsAndBackLeavesStandaloneFirst() {
        val state = NavigationSnapshot(route = "EXPLORE", submitted = "tour", page = 1,
            mode = "GLOBAL", category = "park", filterType = "Zoo", filterRegion = "europe",
            filterCountry = "fr", filterStatus = "Operating", standaloneId = "lieu-1")
        val restored = NavigationSnapshot.decode(NavigationSnapshot.encode(state))
        assertEquals("GLOBAL", restored.mode)
        assertEquals("park", restored.category)
        assertEquals("Zoo", restored.filterType)
        assertEquals("FR", restored.filterCountry)
        assertEquals("lieu-1", restored.standaloneId)
        assertEquals(apf.mobile.application.ParkTypeFilter.ZOO, restored.filters().type)
        assertEquals(apf.mobile.application.SearchCategory.PARK, restored.searchCategory())
        val back = restored.back()
        assertEquals("", back.standaloneId)
        assertEquals("GLOBAL", back.mode)
    }

    @Test fun itemStateRoundTripsAndBackLeavesTheItemFirst() {
        // The park page is scrolled deep into its practical sections and
        // the item page has its own position: the two never mix (Codex
        // review, IMP-037).
        val state = NavigationSnapshot(route = "EXPLORE", submitted = "tour", page = 1,
            parkId = "park-1", itemId = "item-1",
            detailIndex = 42, detailOffset = 300, itemIndex = 3, itemOffset = 40)
        val restored = NavigationSnapshot.decode(NavigationSnapshot.encode(state))
        assertEquals("item-1", restored.itemId)
        assertEquals("park-1", restored.parkId)
        assertEquals(42, restored.detailIndex)
        assertEquals(300, restored.detailOffset)
        assertEquals(3, restored.itemIndex)
        assertEquals(40, restored.itemOffset)
        val back = restored.back()
        assertEquals("", back.itemId)
        // Leaving the item clears only its own scroll fields.
        assertEquals(0, back.itemIndex)
        assertEquals(0, back.itemOffset)
        // The parent park page is still underneath after leaving the
        // item, with its scroll position intact for restoration.
        assertEquals("park-1", back.parkId)
        assertEquals(42, back.detailIndex)
        assertEquals(300, back.detailOffset)
        assertEquals("", back.back().parkId)
        // An unsafe item id is dropped by normalization, never restored.
        assertEquals("", NavigationSnapshot(itemId = "../hidden", page = 1).normalized().itemId)
        // The item scroll fields are bounded like the detail ones.
        val bounded = NavigationSnapshot(itemIndex = 5000, itemOffset = 999999).normalized()
        assertEquals(1000, bounded.itemIndex)
        assertEquals(20000, bounded.itemOffset)
    }

    @Test fun legacySnapshotWithoutExplorerFieldsDecodesWithDefaults() {
        val legacy = """{"route":"EXPLORE","query":"","submitted":"Europa","page":2,"parkId":"park-1","listIndex":3,"listOffset":10,"detailIndex":0,"detailOffset":0}"""
        val restored = NavigationSnapshot.decode(legacy)
        assertEquals("park-1", restored.parkId)
        assertEquals("PARKS", restored.mode)
        assertEquals("", restored.standaloneId)
        assertEquals(0, restored.itemIndex)
        assertEquals(0, restored.itemOffset)
        assertEquals(apf.mobile.application.ParkFilters.NONE, restored.filters())
        assertNull(restored.searchCategory())
    }

    @Test fun unknownExplorerValuesAreDroppedNotSent() {
        val s = NavigationSnapshot(route = "EXPLORE", page = 1, mode = "SIDEWAYS", category = "bogus",
            filterType = "Castle", filterRegion = "moon", filterCountry = "FRA",
            filterAudience = "everyone", filterStatus = "Sleeping", filterClosed = "sometimes",
            standaloneId = "../bad").normalized()
        assertEquals("PARKS", s.mode)
        assertEquals("", s.category)
        assertEquals("", s.filterType)
        assertEquals("", s.filterRegion)
        assertEquals("", s.filterCountry)
        assertEquals("", s.filterAudience)
        assertEquals("", s.filterStatus)
        assertEquals("", s.filterClosed)
        assertEquals("", s.standaloneId)
        // A partial country code survives as a draft but is not a filter yet.
        val draft = NavigationSnapshot(filterCountry = "f").normalized()
        assertEquals("F", draft.filterCountry)
        assertNull(draft.filters().countryCode)
        assertEquals("FR", NavigationSnapshot(filterCountry = "fr").normalized().filters().countryCode)
    }

    @Test fun radarStateRoundTripsAndNormalizes() {
        // IMP-036: radar fields ride the same snapshot; an old snapshot
        // without them decodes with the radar closed and no centre.
        val legacy = NavigationSnapshot.decode("""{"route":"EXPLORE","page":1}""")
        assertFalse(legacy.radarOpen)
        assertNull(legacy.radarCenter())

        val snapshot = NavigationSnapshot(
            route = "EXPLORE", page = 1, radarOpen = true, radarQuery = "Lille",
            radarCenterLat = 50.6292, radarCenterLon = 3.0573,
            radarCenterLabel = "Parc lointain", radarCenterSource = "PLACE",
            radarRadiusKm = 100, radarMode = "LIST",
        )
        val restored = NavigationSnapshot.decode(NavigationSnapshot.encode(snapshot))
        assertTrue(restored.radarOpen)
        assertEquals(50.6292 to 3.0573, restored.radarCenter())
        assertEquals("Parc lointain", restored.radarCenterLabel)
        assertEquals("PLACE", restored.radarCenterSource)
        assertEquals(100, restored.radarRadiusKm)
        assertEquals("LIST", restored.radarMode)

        // Out-of-range values are dropped, never sent anywhere.
        val invalid = NavigationSnapshot(
            radarCenterLat = 91.0, radarCenterLon = -181.0,
            radarRadiusKm = 42, radarMode = "SIDEWAYS", radarCenterSource = "GPS",
        ).normalized()
        assertEquals(0.0, invalid.radarCenterLat)
        assertEquals(0.0, invalid.radarCenterLon)
        assertEquals(50, invalid.radarRadiusKm)
        assertEquals("MAP", invalid.radarMode)
        assertEquals("", invalid.radarCenterSource)
    }

    @Test fun backFromRadarReturnsToExploreThenHome() {
        val radar = NavigationSnapshot(route = "EXPLORE", page = 1, radarOpen = true)
        val explore = radar.back()
        assertFalse(explore.radarOpen)
        assertEquals("EXPLORE", explore.route)
        // A park opened from the radar closes first; the radar stays open.
        val detail = radar.copy(parkId = "park-1")
        val backToRadar = detail.back()
        assertTrue(backToRadar.radarOpen)
        assertEquals("", backToRadar.parkId)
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
