package apf.mobile.presentation.features.catalog.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import apf.mobile.presentation.designsystem.theme.ApfSurfaceShape
import apf.mobile.presentation.designsystem.theme.apfColors
import apf.mobile.presentation.designsystem.theme.apfHardShadow

/**
 * Explorer park card (train 0.3 lot 2, validated mockups): the park
 * name and its location under a flat signature-colour banner. The
 * banner colour is pure decoration, rotated through the site's four
 * signature accents by list position ([bannerIndex]) — it carries no
 * data and claims nothing about the park. The card itself keeps the
 * panel dressing: 22 dp corners, full-strength outline, flat offset
 * shadow, and the focus outline of the previous list entry.
 */
@Composable
internal fun ParkCard(name: String, location: String, bannerIndex: Int, enabled: Boolean,
                      modifier: Modifier = Modifier, onClick: () -> Unit) {
    val p = apfColors
    var focused by remember { mutableStateOf(false) }
    val banner = listOf(p.lime, p.sky, p.mint, p.orange)[bannerIndex.mod(4)]
    Surface(
        onClick = onClick, enabled = enabled,
        modifier = modifier.fillMaxWidth().heightIn(min = 48.dp)
            .apfHardShadow(ApfSurfaceShape, p.shadow)
            .onFocusChanged { focused = it.isFocused },
        shape = ApfSurfaceShape, color = p.panel, contentColor = p.ink,
        border = BorderStroke(if (focused) 3.dp else 2.dp, if (enabled) p.strongLine else p.weakLine),
    ) {
        Column {
            Box(Modifier.fillMaxWidth().height(56.dp).background(banner))
            Column(Modifier.padding(start = 16.dp, end = 16.dp, top = 13.dp, bottom = 15.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(name, style = MaterialTheme.typography.titleLarge)
                if (location.isNotBlank()) Text(location, color = p.muted)
            }
        }
    }
}
