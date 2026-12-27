package apf.mobile.presentation.designsystem.components

import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import apf.mobile.presentation.designsystem.theme.ApfPillShape
import apf.mobile.presentation.designsystem.theme.apfColors

/**
 * Train 0.3 lot 2: the small coloured tag pills of the validated
 * mockups (pastel ground, deep ink of the same hue; translucent ground
 * in dark theme). Read-only information — a visit state, an entry
 * kind — never an action, so no click target is faked. Each ink/ground
 * pair is a palette token pair held at or above 4.5:1 by ApfThemeTest.
 * [liveRegion] keeps the polite screen-reader announcement the plain
 * status text had before the dressing (IMP-033 accessibility audit).
 */
internal enum class ApfChipTone { SUN, SKY, CORAL, MINT, NEUTRAL }

@Composable
internal fun ApfTagChip(text: String, tone: ApfChipTone, modifier: Modifier = Modifier, liveRegion: Boolean = false) {
    val p = apfColors
    val (ground, ink): Pair<Color, Color> = when (tone) {
        ApfChipTone.SUN -> p.chipSun to p.chipSunInk
        ApfChipTone.SKY -> p.chipSky to p.chipSkyInk
        ApfChipTone.CORAL -> p.chipCoral to p.chipCoralInk
        ApfChipTone.MINT -> p.chipMint to p.chipMintInk
        ApfChipTone.NEUTRAL -> p.field to p.muted
    }
    Surface(
        modifier = if (liveRegion) modifier.semantics { this.liveRegion = LiveRegionMode.Polite } else modifier,
        shape = ApfPillShape, color = ground, contentColor = ink,
    ) {
        Text(text, modifier = Modifier.padding(horizontal = 11.dp, vertical = 4.dp),
            style = MaterialTheme.typography.labelLarge)
    }
}
