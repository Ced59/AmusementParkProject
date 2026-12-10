package apf.mobile.presentation.designsystem.components

import androidx.compose.foundation.layout.*
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import apf.mobile.presentation.designsystem.theme.apfColors

@Composable
internal fun ApfScaffold(content: @Composable () -> Unit) {
    Surface(Modifier.fillMaxSize(), color = apfColors.paper, contentColor = apfColors.ink) {
        Box(Modifier.fillMaxSize().safeDrawingPadding().imePadding()) { content() }
    }
}
