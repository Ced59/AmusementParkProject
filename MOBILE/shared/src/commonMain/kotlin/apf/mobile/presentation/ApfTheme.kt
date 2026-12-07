package apf.mobile.presentation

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

private val LocalApfPalette = staticCompositionLocalOf<ApfPalette> { error("APF theme required") }
internal val apfColors: ApfPalette
    @Composable get() = LocalApfPalette.current

internal val ApfSurfaceShape = RoundedCornerShape(2.dp)
private val apfShapes = Shapes(
    extraSmall = ApfSurfaceShape, small = ApfSurfaceShape,
    medium = ApfSurfaceShape, large = ApfSurfaceShape, extraLarge = ApfSurfaceShape,
)

@Composable
internal fun ApfTheme(dark: Boolean = isSystemInDarkTheme(), content: @Composable () -> Unit) {
    val p = apfPalette(dark)
    val scheme = if (dark) darkColorScheme(
        primary = p.orange, onPrimary = p.onAccent,
        primaryContainer = p.panel, onPrimaryContainer = p.ink,
        secondary = p.lime, onSecondary = p.onAccent,
        secondaryContainer = p.panel, onSecondaryContainer = p.ink,
        tertiary = p.sky, onTertiary = p.onAccent,
        tertiaryContainer = p.panel, onTertiaryContainer = p.ink,
        background = p.paper, onBackground = p.ink,
        surface = p.panel, onSurface = p.ink,
        surfaceDim = p.paper, surfaceBright = p.field,
        surfaceContainerLowest = p.field, surfaceContainerLow = p.paper,
        surfaceContainer = p.panel, surfaceContainerHigh = p.panel, surfaceContainerHighest = p.field,
        surfaceVariant = p.field, onSurfaceVariant = p.muted,
        outline = p.controlLine, outlineVariant = p.weakLine, surfaceTint = Color.Transparent,
        error = p.dangerInk, onError = p.onAccent,
        errorContainer = p.panel, onErrorContainer = p.dangerInk,
        inverseSurface = p.ink, inverseOnSurface = p.paper, inversePrimary = apfPalette(false).actionInk,
    ) else lightColorScheme(
        primary = p.orange, onPrimary = p.onAccent,
        primaryContainer = p.panel, onPrimaryContainer = p.ink,
        secondary = p.lime, onSecondary = p.onAccent,
        secondaryContainer = p.panel, onSecondaryContainer = p.ink,
        tertiary = p.sky, onTertiary = p.onAccent,
        tertiaryContainer = p.panel, onTertiaryContainer = p.ink,
        background = p.paper, onBackground = p.ink,
        surface = p.panel, onSurface = p.ink,
        surfaceDim = p.paper, surfaceBright = p.field,
        surfaceContainerLowest = p.field, surfaceContainerLow = p.paper,
        surfaceContainer = p.panel, surfaceContainerHigh = p.panel, surfaceContainerHighest = p.field,
        surfaceVariant = p.field, onSurfaceVariant = p.muted,
        outline = p.controlLine, outlineVariant = p.weakLine, surfaceTint = Color.Transparent,
        error = p.dangerInk, onError = Color.White,
        errorContainer = p.panel, onErrorContainer = p.dangerInk,
        inverseSurface = p.ink, inverseOnSurface = p.paper, inversePrimary = apfPalette(true).actionInk,
    )
    CompositionLocalProvider(LocalApfPalette provides p) {
        MaterialTheme(colorScheme = scheme, shapes = apfShapes, content = content)
    }
}
