package apf.mobile.presentation.designsystem.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import apf.mobile.presentation.designsystem.theme.apfColors
import apf.mobile.presentation.designsystem.theme.ApfSurfaceShape

@Composable
internal fun ApfPanel(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Surface(modifier.fillMaxWidth(), shape = ApfSurfaceShape, color = apfColors.panel,
        contentColor = apfColors.ink, border = BorderStroke(1.dp, apfColors.line)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp), content = content)
    }
}
