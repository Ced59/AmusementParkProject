package apf.mobile.presentation.app

import apf.mobile.presentation.diagnostics.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.foundation.isSystemInDarkTheme
import apf.mobile.application.LocalPreferences
import apf.mobile.application.LocalDiagnostics
import apf.mobile.application.DiagnosticContext
import apf.mobile.application.DiagnosticDeviceProbe
import apf.mobile.application.PackRecipeProbe
import apf.mobile.application.Appearance
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import apf.mobile.application.CatalogResult
import apf.mobile.application.BrowseParks
import androidx.compose.ui.platform.testTag
import apf.mobile.application.Environment
import apf.mobile.domain.ParkPage
import apf.mobile.domain.ParkDetail
import apf.mobile.application.ensureAnonymousIdentity
import kotlinx.coroutines.flow.collect
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.ui.platform.LocalFocusManager
import apf.mobile.resources.*
import org.jetbrains.compose.resources.stringResource

@Composable
fun ApfApp(
    environmentName: String,
    version: String,
    preferences: LocalPreferences,
    onAppearanceChanged: (Boolean) -> Unit = {},
    diagnosticContext: DiagnosticContext = DiagnosticContext(),
    diagnosticProbe: DiagnosticDeviceProbe? = null,
    packRecipeProbe: PackRecipeProbe? = null,
    systemBack: @Composable (Boolean, () -> Unit) -> Unit = { _, _ -> },
) {
    val environment = remember(environmentName) { Environment.fromName(environmentName) }
    val graph = remember(environment, version, diagnosticContext, diagnosticProbe) {
        AppGraph(environment, version, diagnosticContext, diagnosticProbe)
    }
    graph.diagnostics?.let { DiagnosticProfileEffect(it) }
    DisposableEffect(graph) { onDispose { graph.close() } }
    ApfShell(environment, version, preferences, graph.browse, onAppearanceChanged, systemBack, graph.diagnostics,
        if (environment == Environment.DEV) packRecipeProbe else null)
}
