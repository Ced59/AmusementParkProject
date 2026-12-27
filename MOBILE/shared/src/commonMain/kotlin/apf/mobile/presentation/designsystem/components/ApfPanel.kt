package apf.mobile.presentation.designsystem.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import apf.mobile.presentation.designsystem.theme.apfColors
import apf.mobile.presentation.designsystem.theme.ApfSurfaceShape
import apf.mobile.presentation.designsystem.theme.apfHardShadow

/**
 * The one card surface of the app. Train 0.3 lot 2 gives it the
 * mockups' full dressing: 22 dp corners, the full-strength 2 dp
 * outline and the site's flat offset shadow (5 dp, no blur).
 */
@Composable
internal fun ApfPanel(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    val p = apfColors
    Surface(modifier.fillMaxWidth().apfHardShadow(ApfSurfaceShape, p.shadow), shape = ApfSurfaceShape, color = p.panel,
        contentColor = p.ink, border = BorderStroke(2.dp, p.strongLine)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp), content = content)
    }
}
