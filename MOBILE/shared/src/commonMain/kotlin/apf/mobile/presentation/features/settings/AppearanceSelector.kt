package apf.mobile.presentation.features.settings

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import apf.mobile.application.Appearance
import apf.mobile.presentation.designsystem.theme.ApfPillShape
import apf.mobile.presentation.designsystem.theme.apfColors
import apf.mobile.resources.*
import org.jetbrains.compose.resources.stringResource

/**
 * Appearance choice as the mockups' segmented pill (train 0.3 lot 2):
 * one pill track on the secondary surface, the active option as a sun
 * pill with night ink, the others as muted text. Same options, same
 * order as the mockups (Light, Dark, System), same test tags and
 * selectable semantics as the stacked choice chips it replaces; the
 * shared `ApfChoiceChip` keeps serving the other surfaces unchanged.
 */
@Composable
internal fun AppearanceSelector(current: Appearance, onChange: (Appearance) -> Unit) {
    val p = apfColors
    Surface(shape = ApfPillShape, color = p.panelSoft, contentColor = p.ink,
        border = BorderStroke(2.dp, p.strongLine)) {
        Row(Modifier.fillMaxWidth().padding(4.dp).selectableGroup(),
            horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            listOf(Appearance.LIGHT, Appearance.DARK, Appearance.SYSTEM).forEach { option ->
                val label = when (option) {
                    Appearance.SYSTEM -> stringResource(Res.string.theme_system)
                    Appearance.LIGHT -> stringResource(Res.string.theme_light)
                    Appearance.DARK -> stringResource(Res.string.theme_dark)
                }
                var focused by remember(option) { mutableStateOf(false) }
                Surface(
                    modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                        .testTag("appearance:" + option.name)
                        .onFocusChanged { focused = it.isFocused }
                        .selectable(current == option, role = Role.Tab) { onChange(option) },
                    shape = ApfPillShape,
                    color = if (current == option) p.lime else Color.Transparent,
                    contentColor = if (current == option) p.onAccent else p.muted,
                    border = BorderStroke(if (focused) 3.dp else 0.dp,
                        if (focused) p.controlLine else Color.Transparent),
                ) {
                    Box(Modifier.padding(4.dp), contentAlignment = Alignment.Center) {
                        Text(label, textAlign = TextAlign.Center, style = MaterialTheme.typography.labelLarge)
                    }
                }
            }
        }
    }
}
