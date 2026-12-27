package apf.mobile.presentation.designsystem.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import apf.mobile.presentation.designsystem.theme.apfColors
import apf.mobile.presentation.designsystem.theme.ApfPillShape

/** Read-only status, not a fake action. The label remains visible and announced.
 * Train 0.3 lot 2: pill outline chip on the field surface, like the
 * mockups' badges (environment/version, page indicator). */
@Composable
internal fun ApfStatusChip(text: String) {
    val p = apfColors
    Surface(shape = ApfPillShape, color = p.field,
        contentColor = p.ink, border = BorderStroke(1.dp, p.line)) {
        Text(text, modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            style = MaterialTheme.typography.labelLarge)
    }
}
