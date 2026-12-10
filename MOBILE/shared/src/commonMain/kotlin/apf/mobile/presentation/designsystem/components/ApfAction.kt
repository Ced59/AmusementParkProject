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
internal fun ApfAction(text: String, enabled: Boolean, onClick: () -> Unit, primary: Boolean = true,
                       modifier: Modifier = Modifier) {
    val p = apfColors
    var focused by remember { mutableStateOf(false) }
    val target = modifier.heightIn(min = 48.dp).onFocusChanged { focused = it.isFocused }
    if (primary) {
        Button(onClick = onClick, enabled = enabled, modifier = if (focused) target.border(3.dp, p.onAccent, ApfSurfaceShape) else target, shape = ApfSurfaceShape,
            colors = ButtonDefaults.buttonColors(disabledContainerColor = p.panel, disabledContentColor = p.muted)) { Text(text) }
    } else {
        OutlinedButton(onClick = onClick, enabled = enabled, modifier = target, shape = ApfSurfaceShape,
            colors = ButtonDefaults.outlinedButtonColors(contentColor = p.actionInk, disabledContentColor = p.muted),
            border = BorderStroke(if (focused) 3.dp else 1.dp, if (enabled) p.controlLine else p.weakLine)) { Text(text) }
    }
}
