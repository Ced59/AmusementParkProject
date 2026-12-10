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
internal fun ApfField(value: String, onValueChange: (String) -> Unit, label: String, enabled: Boolean, modifier: Modifier = Modifier) {
    val p = apfColors
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
    Text(label, modifier = Modifier.clearAndSetSemantics { }, color = p.ink)
    OutlinedTextField(value = value, onValueChange = onValueChange,
        modifier = modifier.fillMaxWidth().heightIn(min = 56.dp).semantics { contentDescription = label },
        singleLine = true, enabled = enabled, shape = ApfSurfaceShape,
        colors = OutlinedTextFieldDefaults.colors(
            focusedContainerColor = p.field, unfocusedContainerColor = p.field,
            focusedBorderColor = p.actionInk, unfocusedBorderColor = p.controlLine,
            focusedTextColor = p.ink, unfocusedTextColor = p.ink,
            disabledTextColor = p.muted, disabledContainerColor = p.panel,
            disabledBorderColor = p.weakLine, cursorColor = p.actionInk,
        ))
    }
}
