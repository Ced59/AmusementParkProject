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

/** Interactive chip with native selected/disabled semantics and a minimum 48 dp target. */
@Composable
internal fun ApfChoiceChip(text: String, selected: Boolean, enabled: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val p = apfColors
    var focused by remember { mutableStateOf(false) }
    FilterChip(selected = selected, onClick = onClick, enabled = enabled,
        label = { Text(text) },
        leadingIcon = if (selected) { { Text("✓", modifier = Modifier.clearAndSetSemantics { }) } } else null,
        modifier = modifier.heightIn(min = 48.dp).onFocusChanged { focused = it.isFocused }
            .then(if (focused) Modifier.border(3.dp, if (selected) p.onAccent else p.ink, ApfSurfaceShape) else Modifier),
        shape = ApfSurfaceShape,
        colors = FilterChipDefaults.filterChipColors(
            containerColor = p.panel, labelColor = p.ink,
            selectedContainerColor = p.lime, selectedLabelColor = p.onAccent,
            selectedLeadingIconColor = p.onAccent,
            disabledContainerColor = p.panel, disabledLabelColor = p.muted,
            disabledSelectedContainerColor = p.panel,
        ))
}
