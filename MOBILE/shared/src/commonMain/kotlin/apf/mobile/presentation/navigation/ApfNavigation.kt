package apf.mobile.presentation.navigation

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import apf.mobile.presentation.designsystem.theme.*
import apf.mobile.resources.*
import org.jetbrains.compose.resources.stringResource

@Composable
private fun Destination.label(): String = when (this) {
    Destination.HOME -> stringResource(Res.string.nav_home)
    Destination.EXPLORE -> stringResource(Res.string.nav_explore)
    Destination.VISIT -> stringResource(Res.string.nav_visit)
    Destination.PASSPORT -> stringResource(Res.string.nav_passport)
    Destination.ME -> stringResource(Res.string.nav_me)
}

@Composable
internal fun ApfNavigation(current: Destination, onNavigate: (Destination) -> Unit) {
    val p = apfColors
    // Train 0.3: floating pill bar (validated mockups) instead of a full-width bar.
    // Lot 2: full-strength outline and the flat offset shadow (4 dp, no blur)
    // replace the blurred elevation shadow of the foundation lot.
    Box(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 12.dp)) {
        Surface(modifier = Modifier.apfHardShadow(ApfPillShape, p.shadow, 4.dp),
            shape = ApfPillShape, color = p.panel, contentColor = p.ink,
            border = BorderStroke(2.dp, p.strongLine), shadowElevation = 0.dp) {
            BoxWithConstraints(Modifier.fillMaxWidth().padding(4.dp)) {
                val compact = maxWidth < 440.dp || LocalDensity.current.fontScale > 1.3f
                val active = Destination.entries.filter { it.available }
                val all = if (compact) active else Destination.entries
                Row(Modifier.fillMaxWidth().selectableGroup(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    all.forEach { destination ->
                        val label = destination.label()
                        if (destination.available) {
                            var focused by remember(destination) { mutableStateOf(false) }
                            Surface(
                                modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                                    .testTag("destination:" + destination.name)
                                    .onFocusChanged { focused = it.isFocused }
                                    .selectable(current == destination, role = Role.Tab) { onNavigate(destination) },
                                shape = ApfPillShape,
                                color = if (current == destination) p.lime else p.field,
                                contentColor = if (current == destination) p.onAccent else p.ink,
                                border = BorderStroke(if (focused) 3.dp else if (current == destination) 2.dp else 1.dp,
                                    if (focused && current == destination) p.onAccent else p.controlLine),
                            ) {
                                Box(Modifier.padding(4.dp), contentAlignment = androidx.compose.ui.Alignment.Center) {
                                    Text(label, textAlign = TextAlign.Center, style = MaterialTheme.typography.labelLarge)
                                }
                            }
                        } else {
                            // Not a destination until a genuine feature exists: no click or fake screen.
                            Box(Modifier.weight(1f).heightIn(min = 48.dp).padding(4.dp),
                                contentAlignment = androidx.compose.ui.Alignment.Center) {
                                Text(stringResource(Res.string.nav_soon, label), color = p.muted,
                                    textAlign = TextAlign.Center, style = MaterialTheme.typography.labelMedium)
                            }
                        }
                    }
                }
            }
        }
    }
}
