package apf.mobile.presentation.designsystem.components

import apf.mobile.presentation.designsystem.theme.*
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp

@Composable
internal fun ApfScaffold(content: @Composable () -> Unit) {
    Surface(Modifier.fillMaxSize(), color = apfColors.paper, contentColor = apfColors.ink) {
        Box(Modifier.fillMaxSize().safeDrawingPadding().imePadding()) { content() }
    }
}
