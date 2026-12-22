package apf.mobile.presentation.features.settings

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import apf.mobile.application.Appearance
import apf.mobile.application.LocalDiagnostics
import apf.mobile.application.PackRecipeProbe
import apf.mobile.application.OfflineDownloads
import apf.mobile.presentation.features.downloads.PilotInstalledPanel
import apf.mobile.presentation.features.downloads.PilotInstalledStateHolder
import apf.mobile.presentation.features.visit.VisitSessionStateHolder
import apf.mobile.presentation.designsystem.components.*
import apf.mobile.presentation.diagnostics.DiagnosticsPanel
import apf.mobile.presentation.diagnostics.PackRecipePanel
import apf.mobile.presentation.diagnostics.PilotDevicePanel
import apf.mobile.resources.*
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun AppearanceScreen(current: Appearance, diagnostics: LocalDiagnostics? = null, version: String = "", packRecipeProbe: PackRecipeProbe? = null, offlineDownloads: OfflineDownloads? = null, visitHolder: VisitSessionStateHolder? = null, onChange: (Appearance) -> Unit) {
    val scope = rememberCoroutineScope()
    val installedHolder = remember(offlineDownloads, scope, visitHolder) {
        offlineDownloads?.let { PilotInstalledStateHolder(it, scope, visitHolder) }
    }
    DisposableEffect(installedHolder) { onDispose { installedHolder?.close() } }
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
        if (installedHolder != null) PilotInstalledPanel(installedHolder)
        if (diagnostics != null) offlineDownloads?.deviceEnrollment?.let { PilotDevicePanel(it) }
        if (diagnostics != null) DiagnosticsPanel(diagnostics, version)
        if (packRecipeProbe != null) PackRecipePanel(packRecipeProbe)
    }
}
