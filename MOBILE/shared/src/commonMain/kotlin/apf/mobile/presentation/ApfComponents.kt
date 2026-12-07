package apf.mobile.presentation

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

@Composable
internal fun ApfHeading(text: String, major: Boolean = false) {
    Text(text, modifier = Modifier.semantics { heading() },
        style = if (major) MaterialTheme.typography.headlineMedium else MaterialTheme.typography.titleLarge)
}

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

@Composable
internal fun ApfPanel(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Surface(modifier.fillMaxWidth(), shape = ApfSurfaceShape, color = apfColors.panel,
        contentColor = apfColors.ink, border = BorderStroke(1.dp, apfColors.line)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp), content = content)
    }
}

@Composable
internal fun ApfListEntry(title: String, subtitle: String, enabled: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    var focused by remember { mutableStateOf(false) }
    OutlinedCard(onClick = onClick, enabled = enabled,
        modifier = modifier.fillMaxWidth().heightIn(min = 48.dp).onFocusChanged { focused = it.isFocused }, shape = ApfSurfaceShape,
        border = BorderStroke(if (focused) 3.dp else 1.dp, if (enabled) apfColors.controlLine else apfColors.weakLine),
        colors = CardDefaults.outlinedCardColors(containerColor = apfColors.panel, contentColor = apfColors.ink,
            disabledContainerColor = apfColors.panel, disabledContentColor = apfColors.muted)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            if (subtitle.isNotBlank()) Text(subtitle, color = apfColors.muted)
        }
    }
}

@Composable
internal fun ApfStatus(text: String, error: Boolean = false) {
    Text(text, modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
        color = if (error) apfColors.dangerInk else apfColors.muted)
}

/** Read-only status, not a fake action. The label remains visible and announced. */
@Composable
internal fun ApfStatusChip(text: String) {
    Surface(shape = ApfSurfaceShape, color = apfColors.panel,
        contentColor = apfColors.ink, border = BorderStroke(1.dp, apfColors.line)) {
        Text(text, modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            style = MaterialTheme.typography.labelLarge)
    }
}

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

@Composable
internal fun ApfLoading(label: String) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        ApfStatus(label)
        LinearProgressIndicator(Modifier.fillMaxWidth(), color = apfColors.actionInk, trackColor = apfColors.panel)
    }
}
