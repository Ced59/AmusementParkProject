package apf.mobile.presentation.designsystem.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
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
        // Lot 2 dressing tokens.
        assertEquals(Color(0xFF17233F), apfPalette(false).strongLine)
        assertEquals(Color(0xFF5B7CB8), apfPalette(true).strongLine)
        assertEquals(Color(0xFFFFF3D9), apfPalette(false).panelSoft)
        assertEquals(Color(0xFF1A2C52), apfPalette(true).panelSoft)
        assertEquals(Color(0xFF0F5D8A), apfPalette(false).timeInk)
        assertEquals(Color(0xFF3EC1F3), apfPalette(true).timeInk)
        assertEquals(Color(0xFFFFE08A), apfPalette(false).heroStart)
        assertEquals(Color(0xFFFFC21F), apfPalette(true).heroEnd)
        assertEquals(Color(0xFF17233F), apfPalette(true).heroInk)
        assertEquals(Color(0xFF6B4403), apfPalette(false).heroMuted)
        assertEquals(Color(0xFFFFF3D9), apfPalette(false).chipSun)
        assertEquals(Color(0xFF8A4D05), apfPalette(false).chipSunInk)
        assertEquals(Color(0xFFDCF3FE), apfPalette(false).chipSky)
        assertEquals(Color(0xFF0F5D8A), apfPalette(false).chipSkyInk)
        assertEquals(Color(0xFFFFE1DC), apfPalette(false).chipCoral)
        assertEquals(Color(0xFFB3271A), apfPalette(false).chipCoralInk)
        assertEquals(Color(0xFFD8F7EE), apfPalette(false).chipMint)
        assertEquals(Color(0xFF0B6B52), apfPalette(false).chipMintInk)
        assertEquals(Color(0xFFFFD95E), apfPalette(true).chipSunInk)
        assertEquals(Color(0xFF9FE3FD), apfPalette(true).chipSkyInk)
        assertEquals(Color(0xFFFFB3AB), apfPalette(true).chipCoralInk)
        assertEquals(Color(0xFF7FE7CF), apfPalette(true).chipMintInk)
    }

    @Test fun textAndAccentContrast() {
        for (dark in listOf(false, true)) {
            val p = apfPalette(dark)
            for (surface in listOf(p.paper, p.panel, p.field, p.panelSoft)) {
                for (ink in listOf(p.ink, p.muted, p.actionInk, p.successInk, p.infoInk, p.dangerInk, p.timeInk)) {
                    assertTrue(contrast(ink, surface) >= 4.5f, "dark=$dark ink=$ink surface=$surface")
                }
            }
            for (accent in listOf(p.orange, p.lime, p.sky, p.mint)) {
                assertTrue(contrast(p.onAccent, accent) >= 4.5f, "dark=$dark accent=$accent")
            }
            // Lot 2: tag-chip inks stay readable on their ground wherever
            // the chip lands (dark grounds are translucent tints, so the
            // effective ground is the composite over each surface).
            val chips = listOf(
                p.chipSun to p.chipSunInk, p.chipSky to p.chipSkyInk,
                p.chipCoral to p.chipCoralInk, p.chipMint to p.chipMintInk,
            )
            for ((ground, ink) in chips) {
                for (surface in listOf(p.paper, p.panel, p.field, p.panelSoft)) {
                    assertTrue(contrast(ink, ground.compositeOver(surface)) >= 4.5f,
                        "dark=$dark chip ink=$ink over=$surface")
                }
            }
            // Lot 2: the sun hero keeps its fixed night inks on both
            // gradient stops, in both themes.
            for (stop in listOf(p.heroStart, p.heroEnd)) {
                assertTrue(contrast(p.heroInk, stop) >= 4.5f, "dark=$dark hero stop=$stop")
                assertTrue(contrast(p.heroMuted, stop) >= 4.5f, "dark=$dark hero stop=$stop")
            }
            // Decorative outlines are distinct from essential control boundaries.
            for (surface in listOf(p.paper, p.panel, p.field)) {
                assertTrue(contrast(p.controlLine, surface) >= 3f)
                assertTrue(contrast(p.strongLine, surface) >= 3f)
                assertTrue(contrast(p.ink, surface) >= 4.5f)
            }
            assertTrue(contrast(p.onAccent, p.orange) >= 3f)
            assertTrue(contrast(p.onAccent, p.lime) >= 3f)
        }
    }
}
