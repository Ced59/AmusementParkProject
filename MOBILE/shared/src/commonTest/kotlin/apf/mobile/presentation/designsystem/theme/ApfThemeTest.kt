package apf.mobile.presentation.designsystem.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import kotlin.test.Test
import kotlin.test.assertTrue
import kotlin.test.assertEquals

class ApfThemeTest {
    private fun contrast(a: Color, b: Color): Float {
        val x = a.luminance()
        val y = b.luminance()
        return (maxOf(x, y) + 0.05f) / (minOf(x, y) + 0.05f)
    }

    @Test fun canonicalPaletteIsStable() {
        assertEquals(Color(0xFFFDF3DC), apfPalette(false).paper)
        assertEquals(Color(0xFF0A1226), apfPalette(true).paper)
        assertEquals(Color(0xFFFF5A49), apfPalette(false).orange)
        assertEquals(Color(0xFFFF5A49), apfPalette(true).orange)
        assertEquals(Color(0xFFFFC21F), apfPalette(false).lime)
        assertEquals(Color(0xFF3EC1F3), apfPalette(true).sky)
        assertEquals(Color(0xFF2EC4A6), apfPalette(false).mint)
    }

    @Test fun textAndAccentContrast() {
        for (dark in listOf(false, true)) {
            val p = apfPalette(dark)
            for (surface in listOf(p.paper, p.panel, p.field)) {
                for (ink in listOf(p.ink, p.muted, p.actionInk, p.successInk, p.infoInk, p.dangerInk)) {
                    assertTrue(contrast(ink, surface) >= 4.5f, "dark=$dark ink=$ink surface=$surface")
                }
            }
            for (accent in listOf(p.orange, p.lime, p.sky, p.mint)) {
                assertTrue(contrast(p.onAccent, accent) >= 4.5f, "dark=$dark accent=$accent")
            }
            // Decorative outlines are distinct from essential control boundaries.
            for (surface in listOf(p.paper, p.panel, p.field)) {
                assertTrue(contrast(p.controlLine, surface) >= 3f)
                assertTrue(contrast(p.ink, surface) >= 4.5f)
            }
            assertTrue(contrast(p.onAccent, p.orange) >= 3f)
            assertTrue(contrast(p.onAccent, p.lime) >= 3f)
        }
    }
}
