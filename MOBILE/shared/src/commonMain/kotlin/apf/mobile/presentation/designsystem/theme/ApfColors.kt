package apf.mobile.presentation.designsystem.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

/** Native mapping of docs/design-v6/V6-DESIGN-TOKENS.md, no dynamic OS palette. */
@Immutable
internal data class ApfPalette(
    val paper: Color, val ink: Color, val muted: Color,
    val panel: Color, val field: Color, val line: Color, val weakLine: Color,
    val orange: Color, val lime: Color, val sky: Color,
    val actionInk: Color, val successInk: Color, val infoInk: Color,
    val dangerInk: Color, val onAccent: Color,
    val controlLine: Color = muted,
)

internal fun apfPalette(dark: Boolean): ApfPalette = if (dark) {
    ApfPalette(
        Color(0xFF151A17), Color(0xFFF5F5EC), Color(0xFFBBC5BC),
        Color(0xFF252C26), Color(0xFF1C241E), Color(0xFF67716A), Color(0xFF38433B),
        Color(0xFFFF7551), Color(0xFFD1EC70), Color(0xFF49C9DF),
        Color(0xFFFF7551), Color(0xFFD1EC70), Color(0xFF49C9DF),
        Color(0xFFFF8FAE), Color(0xFF101512),
    )
} else {
    ApfPalette(
        Color(0xFFF7F6F0), Color(0xFF19201D), Color(0xFF57605A),
        Color(0xFFEEEFE8), Color(0xFFFFFFFF), Color(0xFFAEB7AE), Color(0xFFD8DDD5),
        Color(0xFFE54B28), Color(0xFFD5ED60), Color(0xFF0C8CA3),
        Color(0xFF9A2C15), Color(0xFF495A00), Color(0xFF075F6E),
        Color(0xFF9C1643), Color(0xFF101512),
    )
}

internal val LocalApfPalette = staticCompositionLocalOf<ApfPalette> { error("APF theme required") }
internal val apfColors: ApfPalette
    @Composable get() = LocalApfPalette.current
