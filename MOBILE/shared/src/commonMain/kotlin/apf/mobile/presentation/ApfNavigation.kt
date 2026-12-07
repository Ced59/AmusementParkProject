package apf.mobile.presentation

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import apf.mobile.application.Appearance
import apf.mobile.application.Environment
import apf.mobile.resources.*
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun ApfNavigation(current: Destination, onNavigate: (Destination) -> Unit) {
    Surface(color = apfColors.panel, contentColor = apfColors.ink) {
        Column {
            HorizontalDivider(color = apfColors.line)
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(8.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                Destination.entries.forEach { destination ->
                    val label = when (destination) {
                        Destination.HOME -> stringResource(Res.string.nav_home)
                        Destination.EXPLORE -> stringResource(Res.string.nav_explore)
                        Destination.VISIT -> stringResource(Res.string.nav_visit)
                        Destination.PASSPORT -> stringResource(Res.string.nav_passport)
                        Destination.ME -> stringResource(Res.string.nav_me)
                    }
                    val text = if (destination.available) label else stringResource(Res.string.nav_soon, label)
                    ApfChoiceChip(text, current == destination, destination.available) { onNavigate(destination) }
                }
            }
        }
    }
}

@Composable
internal fun HomeScreen(environment: Environment, version: String, onExplore: () -> Unit) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)) {
        ApfHeading("Amusement Parks Fun", major = true)
        if (environment != Environment.PRODUCTION)
            ApfStatusChip("APF " + environment.label + if (version.isBlank()) "" else " · $version")
        ApfPanel {
            ApfHeading(stringResource(Res.string.home_title), major = true)
            Text(stringResource(Res.string.intro))
            ApfAction(stringResource(Res.string.explore), true, onExplore, modifier = Modifier.fillMaxWidth())
        }
    }
}

@Composable
internal fun AppearanceScreen(current: Appearance, onChange: (Appearance) -> Unit) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)) {
        ApfHeading(stringResource(Res.string.nav_me), major = true)
        ApfPanel {
            ApfHeading(stringResource(Res.string.appearance))
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Appearance.entries.forEach { option ->
                    val label = when (option) {
                        Appearance.SYSTEM -> stringResource(Res.string.theme_system)
                        Appearance.LIGHT -> stringResource(Res.string.theme_light)
                        Appearance.DARK -> stringResource(Res.string.theme_dark)
                    }
                    ApfChoiceChip(label, current == option, true) { onChange(option) }
                }
            }
        }
    }
}
