package apf.mobile.presentation.navigation

import apf.mobile.application.Appearance
import kotlin.test.*

class NavigationTest {
    @Test fun unsupportedOrUnavailableRouteFallsBack() {
        for (value in listOf(null, "bogus", "VISIT", "PASSPORT"))
            assertEquals(Destination.HOME, Destination.fromStored(value))
        assertEquals(Destination.EXPLORE, Destination.fromStored("EXPLORE"))
        assertEquals(Destination.ME, Destination.fromStored("ME"))
    }

    @Test fun appearanceRespectsExplicitChoiceAndSystemFallback() {
        assertEquals(Appearance.SYSTEM, Appearance.fromStored("invalid"))
        assertEquals(Appearance.SYSTEM, Appearance.fromStored(null))
        assertTrue(Appearance.SYSTEM.isDark(true))
        assertFalse(Appearance.SYSTEM.isDark(false))
        assertFalse(Appearance.LIGHT.isDark(true))
        assertTrue(Appearance.DARK.isDark(false))
        for (choice in Appearance.entries) assertEquals(choice, Appearance.fromStored(choice.name))
    }
}
