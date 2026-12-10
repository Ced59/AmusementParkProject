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
import apf.mobile.presentation.designsystem.theme.ApfSurfaceShape

/** Read-only status, not a fake action. The label remains visible and announced. */
@Composable
internal fun ApfStatusChip(text: String) {
    Surface(shape = ApfSurfaceShape, color = apfColors.panel,
        contentColor = apfColors.ink, border = BorderStroke(1.dp, apfColors.line)) {
        Text(text, modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            style = MaterialTheme.typography.labelLarge)
    }
}
