package apf.mobile.presentation.designsystem.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import apf.mobile.presentation.designsystem.theme.apfColors
import apf.mobile.presentation.designsystem.theme.ApfPillShape
import apf.mobile.presentation.designsystem.theme.apfHardShadow

@Composable
internal fun ApfAction(text: String, enabled: Boolean, onClick: () -> Unit, primary: Boolean = true,
                       modifier: Modifier = Modifier, danger: Boolean = false) {
    val p = apfColors
    var focused by remember { mutableStateOf(false) }
    val target = modifier.heightIn(min = 48.dp).onFocusChanged { focused = it.isFocused }
    if (primary) {
        // Lot 2: the primary pill carries the mockups' flat offset shadow (3 dp).
        val primaryTarget = target.apfHardShadow(ApfPillShape, p.shadow, 3.dp)
        Button(onClick = onClick, enabled = enabled, modifier = if (focused) primaryTarget.border(3.dp, p.onAccent, ApfPillShape) else primaryTarget, shape = ApfPillShape,
            colors = ButtonDefaults.buttonColors(disabledContainerColor = p.panel, disabledContentColor = p.muted)) { Text(text) }
    } else {
        // Lot 2: the mockups' danger outline (e.g. removing a download)
        // — danger ink text and border instead of the action ink.
        OutlinedButton(onClick = onClick, enabled = enabled, modifier = target, shape = ApfPillShape,
            colors = ButtonDefaults.outlinedButtonColors(
                contentColor = if (danger) p.dangerInk else p.actionInk, disabledContentColor = p.muted),
            border = BorderStroke(if (focused) 3.dp else 1.dp,
                if (!enabled) p.weakLine else if (danger) p.dangerInk else p.controlLine)) { Text(text) }
    }
}
