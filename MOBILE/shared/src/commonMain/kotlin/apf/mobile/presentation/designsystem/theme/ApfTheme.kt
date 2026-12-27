package apf.mobile.presentation.designsystem.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

internal val ApfSurfaceShape = RoundedCornerShape(22.dp)
internal val ApfPillShape = RoundedCornerShape(percent = 50)
private val apfShapes = Shapes(
    extraSmall = RoundedCornerShape(10.dp), small = RoundedCornerShape(14.dp),
    medium = ApfSurfaceShape, large = ApfSurfaceShape, extraLarge = RoundedCornerShape(32.dp),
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
        MaterialTheme(colorScheme = scheme, shapes = apfShapes, typography = apfTypography(), content = content)
    }
}
