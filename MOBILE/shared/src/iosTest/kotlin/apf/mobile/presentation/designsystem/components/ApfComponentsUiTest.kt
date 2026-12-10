package apf.mobile.presentation.designsystem.components

import apf.mobile.presentation.designsystem.theme.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.*
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import kotlin.test.Test

@OptIn(ExperimentalTestApi::class)
class ApfComponentsUiTest {
    @Test fun smallWidthsLargeTextAndLandscape() = runComposeUiTest {
        var width by mutableStateOf(320.dp)
        var height by mutableStateOf(568.dp)
        var dark by mutableStateOf(false)
        var selected by mutableStateOf(false)
        var query by mutableStateOf("")
        var clicks by mutableStateOf(0)
        val label = "Sehr langer zugänglicher Suchbegriff"
        setContent {
            val density = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(density.density, 2f)) {
                ApfTheme(dark) {
                    Column(Modifier.width(width).height(height).verticalScroll(rememberScrollState())) {
                        ApfHeading(label, major = true)
                        ApfField(query, { query = it }, label, true)
                        ApfAction("Search", true, { clicks++ }, modifier = Modifier.fillMaxWidth())
                        ApfAction("Unavailable", false, {}, primary = false)
                        ApfChoiceChip("Selected filter", selected, true) { selected = !selected }
                        ApfListEntry("Long amusement park name", "Long location", true) { clicks++ }
                        ApfStatus("No parks found")
                    }
                }
            }
        }
        for ((w, ht) in listOf(320 to 568, 360 to 640, 390 to 844, 414 to 896, 568 to 320)) {
            for (isDark in listOf(false, true)) {
                runOnIdle { width = w.dp; height = ht.dp; dark = isDark; selected = false }
                onNodeWithContentDescription(label).performScrollTo().assertIsDisplayed().assertHeightIsAtLeast(56.dp)
                onNodeWithText("Search").performScrollTo().assertIsDisplayed().assertHeightIsAtLeast(48.dp).performClick()
                onNodeWithText("Unavailable").performScrollTo().assertIsNotEnabled()
                onNodeWithText("Selected filter").performScrollTo().assertIsNotSelected().performClick().assertIsSelected()
                onNodeWithText("Long amusement park name").performScrollTo().assertIsDisplayed().assertHeightIsAtLeast(48.dp)
            }
        }
        runOnIdle { kotlin.test.assertEquals(10, clicks) }
    }
}
