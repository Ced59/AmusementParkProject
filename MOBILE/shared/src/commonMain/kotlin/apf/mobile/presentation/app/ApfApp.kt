package apf.mobile.presentation.app

import androidx.compose.runtime.*
import apf.mobile.application.Environment
import apf.mobile.application.LocalPreferences
import apf.mobile.application.DiagnosticContext
import apf.mobile.application.DiagnosticDeviceProbe
import apf.mobile.application.PackRecipeProbe
import apf.mobile.application.OfflineDownloads
import apf.mobile.presentation.diagnostics.DiagnosticProfileEffect

@Composable
fun ApfApp(
    environmentName: String,
    version: String,
    preferences: LocalPreferences,
    onAppearanceChanged: (Boolean) -> Unit = {},
    diagnosticContext: DiagnosticContext = DiagnosticContext(),
    diagnosticProbe: DiagnosticDeviceProbe? = null,
    packRecipeProbe: PackRecipeProbe? = null,
    offlineDownloads: OfflineDownloads? = null,
    deepLinkUrl: String? = null,
    onDeepLinkConsumed: () -> Unit = {},
    onOpenWebUrl: ((String) -> Unit)? = null,
    systemBack: @Composable (Boolean, () -> Unit) -> Unit = { _, _ -> },
) {
    val environment = remember(environmentName) { Environment.fromName(environmentName) }
    val graph = remember(environment, version, diagnosticContext, diagnosticProbe) {
        AppGraph(environment, version, diagnosticContext, diagnosticProbe)
    }
    graph.diagnostics?.let { DiagnosticProfileEffect(it) }
    DisposableEffect(graph) { onDispose { graph.close() } }
    ApfShell(environment, version, preferences, graph.browse, onAppearanceChanged, systemBack, graph.diagnostics,
        if (environment == Environment.DEV) packRecipeProbe else null,
        if (environment == Environment.DEV) offlineDownloads else null,
        deepLinkUrl, onDeepLinkConsumed, onOpenWebUrl)
}
