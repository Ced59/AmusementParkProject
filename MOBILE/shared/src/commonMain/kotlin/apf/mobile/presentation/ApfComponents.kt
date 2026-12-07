package apf.mobile.presentation

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp

@Composable
internal fun ApfScaffold(content: @Composable () -> Unit) {
    Surface(Modifier.fillMaxSize(), color = apfColors.paper, contentColor = apfColors.ink) {
        Box(Modifier.fillMaxSize().safeDrawingPadding()) { content() }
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
    val target = modifier.heightIn(min = 48.dp)
    if (primary) {
        Button(onClick = onClick, enabled = enabled, modifier = target, shape = ApfSurfaceShape) { Text(text) }
    } else {
        OutlinedButton(onClick = onClick, enabled = enabled, modifier = target, shape = ApfSurfaceShape,
            colors = ButtonDefaults.outlinedButtonColors(contentColor = apfColors.actionInk),
            border = BorderStroke(1.dp, if (enabled) apfColors.line else apfColors.weakLine)) { Text(text) }
    }
}

@Composable
internal fun ApfField(value: String, onValueChange: (String) -> Unit, label: String, enabled: Boolean) {
    val p = apfColors
    OutlinedTextField(value = value, onValueChange = onValueChange, label = { Text(label) },
        modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp),
        singleLine = true, enabled = enabled, shape = ApfSurfaceShape,
        colors = OutlinedTextFieldDefaults.colors(
            focusedContainerColor = p.field, unfocusedContainerColor = p.field,
            focusedBorderColor = p.actionInk, unfocusedBorderColor = p.line,
            focusedLabelColor = p.actionInk, unfocusedLabelColor = p.muted, cursorColor = p.actionInk,
        ))
}

@Composable
internal fun ApfPanel(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Surface(modifier.fillMaxWidth(), shape = ApfSurfaceShape, color = apfColors.panel,
        contentColor = apfColors.ink, border = BorderStroke(1.dp, apfColors.line)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp), content = content)
    }
}

@Composable
internal fun ApfListEntry(title: String, subtitle: String, enabled: Boolean, onClick: () -> Unit) {
    OutlinedCard(onClick = onClick, enabled = enabled,
        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp), shape = ApfSurfaceShape,
        border = BorderStroke(1.dp, apfColors.line),
        colors = CardDefaults.outlinedCardColors(containerColor = apfColors.panel, contentColor = apfColors.ink)) {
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
