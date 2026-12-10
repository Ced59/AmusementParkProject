package apf.mobile.presentation.designsystem.components

import androidx.compose.foundation.layout.*
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import apf.mobile.presentation.designsystem.theme.apfColors

@Composable
internal fun ApfLoading(label: String) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        ApfStatus(label)
        LinearProgressIndicator(Modifier.fillMaxWidth(), color = apfColors.actionInk, trackColor = apfColors.panel)
    }
}
