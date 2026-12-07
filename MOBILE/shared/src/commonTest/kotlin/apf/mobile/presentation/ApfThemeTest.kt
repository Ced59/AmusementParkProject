package apf.mobile.presentation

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
        assertEquals(Color(0xFFF7F6F0), apfPalette(false).paper)
        assertEquals(Color(0xFF151A17), apfPalette(true).paper)
        assertEquals(Color(0xFFE54B28), apfPalette(false).orange)
        assertEquals(Color(0xFFFF7551), apfPalette(true).orange)
    }

    @Test fun textAndAccentContrast() {
        for (dark in listOf(false, true)) {
            val p = apfPalette(dark)
            for (surface in listOf(p.paper, p.panel, p.field)) {
                for (ink in listOf(p.ink, p.muted, p.actionInk, p.successInk, p.infoInk, p.dangerInk)) {
                    assertTrue(contrast(ink, surface) >= 4.5f, "dark=$dark ink=$ink surface=$surface")
                }
            }
            for (accent in listOf(p.orange, p.lime, p.sky)) {
                assertTrue(contrast(p.onAccent, accent) >= 4.5f, "dark=$dark accent=$accent")
            }
            // The dark canonical outline is decorative on elevated panels; essential controls
            // use the muted ink or focused action ink (verified above).
            assertTrue(contrast(p.line, p.paper) >= 3f)
        }
    }
}
