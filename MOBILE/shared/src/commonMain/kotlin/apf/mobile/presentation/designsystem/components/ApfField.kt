package apf.mobile.presentation.designsystem.components

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.semantics
import apf.mobile.presentation.designsystem.theme.apfColors
import apf.mobile.presentation.designsystem.theme.ApfSurfaceShape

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
