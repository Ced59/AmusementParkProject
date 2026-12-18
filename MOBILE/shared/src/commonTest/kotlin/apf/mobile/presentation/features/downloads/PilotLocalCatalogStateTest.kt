package apf.mobile.presentation.features.downloads

import apf.mobile.application.OfflineLocalItem
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class PilotLocalCatalogStateTest {
    private val items = listOf(
        OfflineLocalItem("i1", "Grand Huit", "Zone A", "Attraction", "RollerCoaster", true),
        OfflineLocalItem("i2", "Snack du lac", null, "Restaurant", "Snack", false),
        OfflineLocalItem("i3", "Bateau pirate", "Zone A", "Attraction", "FlatRide", true),
    )

    @Test fun combinedSearchAndCategoryFilter() {
        val state = PilotLocalCatalogState(query = "zone a", category = "Attraction")
        assertEquals(listOf("i1", "i3"), state.visible(items).map { it.id })
        assertEquals(listOf("i1"), state.copy(query = "huit").visible(items).map { it.id })
        assertEquals(emptyList(), state.copy(category = "Restaurant").visible(items))
    }

    @Test fun emptyResultAndCategories() {
        assertEquals(emptyList(), PilotLocalCatalogState(query = "introuvable").visible(items))
        assertEquals(listOf("Attraction", "Restaurant"), PilotLocalCatalogState().categories(items))
        assertEquals(items, PilotLocalCatalogState().visible(items))
    }

    @Test fun openAndCloseItemSelection() {
        val opened = PilotLocalCatalogState().copy(selectedId = "i2")
        assertEquals("Snack du lac", opened.selected(items)?.name)
        assertNull(opened.copy(selectedId = null).selected(items))
        assertNull(opened.copy(selectedId = "absent").selected(items))
    }

    @Test fun categoryToggle() {
        val state = PilotLocalCatalogState().toggleCategory("Attraction")
        assertEquals("Attraction", state.category)
        assertNull(state.toggleCategory("Attraction").category)
    }
}
