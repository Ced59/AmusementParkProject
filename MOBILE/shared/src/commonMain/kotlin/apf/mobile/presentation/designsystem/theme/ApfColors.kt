package apf.mobile.presentation.designsystem.theme

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

/**
 * Train 0.3 design system: native mapping of the site's "fun" identity
 * (FRONT design-v2 tokens and the validated mobile mockups of 2026-12-27).
 * No dynamic OS palette. Field names keep their historical roles:
 * [orange] is the primary accent (site coral), [lime] the sun accent,
 * [sky] the sky accent; [mint] completes the site palette.
 * Text inks are chosen so every text/surface and on-accent/accent pair
 * stays at or above 4.5:1 (see ApfThemeTest).
 *
 * Lot 2 adds the per-screen dressing tokens from the same mockups:
 * [strongLine] (the full-strength card/navigation outline), [shadow]
 * (the flat offset "hard shadow" colour, translucent so it lands on any
 * surface), the four pastel tag-chip pairs, the journal [timeInk], the
 * [panelSoft] secondary surface (mockups' "surface 2") and
 * the park-hero gradient pair with its fixed night inks (the sun hero
 * keeps dark text in both themes, like the site).
 */
@Immutable
internal data class ApfPalette(
    val paper: Color, val ink: Color, val muted: Color,
    val panel: Color, val field: Color, val line: Color, val weakLine: Color,
    val orange: Color, val lime: Color, val sky: Color, val mint: Color,
    val actionInk: Color, val successInk: Color, val infoInk: Color,
    val dangerInk: Color, val onAccent: Color,
    val strongLine: Color, val shadow: Color, val timeInk: Color,
    val heroStart: Color, val heroEnd: Color, val heroInk: Color, val heroMuted: Color,
    val chipSun: Color, val chipSunInk: Color,
    val chipSky: Color, val chipSkyInk: Color,
    val chipCoral: Color, val chipCoralInk: Color,
    val chipMint: Color, val chipMintInk: Color,
    val panelSoft: Color,
    val controlLine: Color = muted,
)

internal fun apfPalette(dark: Boolean): ApfPalette = if (dark) {
    ApfPalette(
        Color(0xFF0A1226), Color(0xFFFFFFFF), Color(0xFFA9BDE8),
        Color(0xFF13264A), Color(0xFF101F42), Color(0xFF5B7CB8), Color(0xFF27406E),
        Color(0xFFFF5A49), Color(0xFFFFC21F), Color(0xFF3EC1F3), Color(0xFF2EC4A6),
        Color(0xFFFF9A8A), Color(0xFF5FE3C6), Color(0xFF7FD8FA),
        Color(0xFFFF9FB6), Color(0xFF0E1A33),
        // Lot 2: dark chips keep the mockups' translucent signature tints
        // (18-22 % over the surface below) with their pale inks.
        Color(0xFF5B7CB8), Color(0x73000000), Color(0xFF3EC1F3),
        Color(0xFFFFE08A), Color(0xFFFFC21F), Color(0xFF17233F), Color(0xFF6B4403),
        Color(0x2EFFC21F), Color(0xFFFFD95E),
        Color(0x2E3EC1F3), Color(0xFF9FE3FD),
        Color(0x38FF5A49), Color(0xFFFFB3AB),
        Color(0x332EC4A6), Color(0xFF7FE7CF),
        Color(0xFF1A2C52),
    )
} else {
    ApfPalette(
        Color(0xFFFDF3DC), Color(0xFF17233F), Color(0xFF4A5878),
        Color(0xFFFFFDF6), Color(0xFFFFFFFF), Color(0xFFC9BFA5), Color(0xFFE9E0C8),
        Color(0xFFFF5A49), Color(0xFFFFC21F), Color(0xFF3EC1F3), Color(0xFF2EC4A6),
        Color(0xFFB02E20), Color(0xFF0B6E57), Color(0xFF0F5D8A),
        Color(0xFF9C1643), Color(0xFF17233F),
        Color(0xFF17233F), Color(0x2417233F), Color(0xFF0F5D8A),
        Color(0xFFFFE08A), Color(0xFFFFC21F), Color(0xFF17233F), Color(0xFF6B4403),
        Color(0xFFFFF3D9), Color(0xFF8A4D05),
        Color(0xFFDCF3FE), Color(0xFF0F5D8A),
        Color(0xFFFFE1DC), Color(0xFFB3271A),
        Color(0xFFD8F7EE), Color(0xFF0B6B52),
        Color(0xFFFFF3D9),
    )
}

internal val LocalApfPalette = staticCompositionLocalOf<ApfPalette> { error("APF theme required") }
internal val apfColors: ApfPalette
    @Composable get() = LocalApfPalette.current
