package apf.mobile.presentation

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import apf.mobile.application.Appearance
import apf.mobile.application.LocalDiagnostics
import apf.mobile.application.PackRecipeProbe
import apf.mobile.application.Environment
import apf.mobile.application.OfflineDownloads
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
    Surface(color = p.panel, contentColor = p.ink) {
        Column(Modifier.fillMaxWidth()) {
            HorizontalDivider(color = p.line)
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
                                shape = ApfSurfaceShape,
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

@Composable
internal fun HomeScreen(environment: Environment, version: String, onboarding: Boolean,
                        onDismiss: () -> Unit, onExplore: () -> Unit) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)) {
        ApfHeading("Amusement Parks Fun", major = true)
        if (environment != Environment.PRODUCTION)
            ApfStatusChip("APF " + environment.label + if (version.isBlank()) "" else " · $version")
        if (onboarding) ApfPanel {
            ApfHeading(stringResource(Res.string.welcome))
            Text(stringResource(Res.string.local_intro))
            Text(stringResource(Res.string.system_language))
            ApfAction(stringResource(Res.string.continue_anonymous), true, onDismiss, modifier = Modifier.fillMaxWidth())
        }
        ApfPanel {
            ApfHeading(stringResource(Res.string.home_title), major = true)
            Text(stringResource(Res.string.intro))
            ApfAction(stringResource(Res.string.explore), true, onExplore, modifier = Modifier.fillMaxWidth())
        }
        ApfPanel {
            ApfHeading(stringResource(Res.string.upcoming))
            Text(stringResource(Res.string.nav_soon, stringResource(Res.string.nav_visit)))
            Text(stringResource(Res.string.nav_soon, stringResource(Res.string.nav_passport)))
        }
    }
}

@Composable
internal fun AppearanceScreen(current: Appearance, diagnostics: LocalDiagnostics? = null, version: String = "", packRecipeProbe: PackRecipeProbe? = null, offlineDownloads: OfflineDownloads? = null, onChange: (Appearance) -> Unit) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)) {
        ApfHeading(stringResource(Res.string.nav_me), major = true)
        ApfPanel {
            ApfHeading(stringResource(Res.string.appearance))
            Column(Modifier.fillMaxWidth().selectableGroup(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Appearance.entries.forEach { option ->
                    val label = when (option) {
                        Appearance.SYSTEM -> stringResource(Res.string.theme_system)
                        Appearance.LIGHT -> stringResource(Res.string.theme_light)
                        Appearance.DARK -> stringResource(Res.string.theme_dark)
                    }
                    ApfChoiceChip(label, current == option, true, modifier = Modifier.testTag("appearance:" + option.name)) { onChange(option) }
                }
            }
        }
        ApfPanel {
            ApfHeading(stringResource(Res.string.privacy))
            Text(stringResource(Res.string.local_intro))
            Text(stringResource(Res.string.system_language))
        }
        if (offlineDownloads != null) PilotInstalledPanel(offlineDownloads)
        if (diagnostics != null) DiagnosticsPanel(diagnostics, version)
        if (packRecipeProbe != null) PackRecipePanel(packRecipeProbe)
    }
}
