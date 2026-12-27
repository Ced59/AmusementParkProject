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
 */
@Immutable
internal data class ApfPalette(
    val paper: Color, val ink: Color, val muted: Color,
    val panel: Color, val field: Color, val line: Color, val weakLine: Color,
    val orange: Color, val lime: Color, val sky: Color, val mint: Color,
    val actionInk: Color, val successInk: Color, val infoInk: Color,
    val dangerInk: Color, val onAccent: Color,
    val controlLine: Color = muted,
)

internal fun apfPalette(dark: Boolean): ApfPalette = if (dark) {
    ApfPalette(
        Color(0xFF0A1226), Color(0xFFFFFFFF), Color(0xFFA9BDE8),
        Color(0xFF13264A), Color(0xFF101F42), Color(0xFF5B7CB8), Color(0xFF27406E),
        Color(0xFFFF5A49), Color(0xFFFFC21F), Color(0xFF3EC1F3), Color(0xFF2EC4A6),
        Color(0xFFFF9A8A), Color(0xFF5FE3C6), Color(0xFF7FD8FA),
        Color(0xFFFF9FB6), Color(0xFF0E1A33),
    )
} else {
    ApfPalette(
        Color(0xFFFDF3DC), Color(0xFF17233F), Color(0xFF4A5878),
        Color(0xFFFFFDF6), Color(0xFFFFFFFF), Color(0xFFC9BFA5), Color(0xFFE9E0C8),
        Color(0xFFFF5A49), Color(0xFFFFC21F), Color(0xFF3EC1F3), Color(0xFF2EC4A6),
        Color(0xFFB02E20), Color(0xFF0B6E57), Color(0xFF0F5D8A),
        Color(0xFF9C1643), Color(0xFF17233F),
    )
}

internal val LocalApfPalette = staticCompositionLocalOf<ApfPalette> { error("APF theme required") }
internal val apfColors: ApfPalette
    @Composable get() = LocalApfPalette.current
