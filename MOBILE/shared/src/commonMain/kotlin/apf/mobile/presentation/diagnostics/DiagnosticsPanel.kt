package apf.mobile.presentation.diagnostics

import apf.mobile.presentation.designsystem.theme.*
import apf.mobile.presentation.designsystem.components.*
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import apf.mobile.application.LocalDiagnostics
import apf.mobile.resources.*
import org.jetbrains.compose.resources.stringResource

/** Kept above navigation so a voluntary frame sample continues while exploring the app. */
@Composable
internal fun DiagnosticProfileEffect(diagnostics: LocalDiagnostics) {
    if (!diagnostics.canProfile) return
    val state by diagnostics.state.collectAsState()
    LaunchedEffect(state.generation, state.profileRequest) {
        if (state.profiling) diagnostics.runRequestedProfile(state)
    }
}

@Composable
internal fun DiagnosticsPanel(diagnostics: LocalDiagnostics, version: String) {
    val state by diagnostics.state.collectAsState()
    var json by remember(state.generation) { mutableStateOf(false) }
    ApfPanel(Modifier.testTag("dev:diagnostics")) {
        ApfHeading(stringResource(Res.string.diagnostics_title))
        Text(stringResource(Res.string.diagnostics_local))
        ApfChoiceChip(stringResource(Res.string.diagnostics_enable), state.enabled, true,
            modifier = Modifier.testTag("dev:diagnostics:enable")) {
            diagnostics.setEnabled(!state.enabled)
        }
        if (state.enabled) {
            ApfAction(stringResource(Res.string.diagnostics_clear), true, diagnostics::clear, primary = false)
            if (diagnostics.canProfile) {
                Text(stringResource(Res.string.diagnostics_profile_hint))
                ApfAction(stringResource(if (state.profiling) Res.string.diagnostics_profiling else Res.string.diagnostics_profile),
                    !state.profiling, diagnostics::requestProfile, primary = false,
                    modifier = Modifier.testTag("dev:diagnostics:profile"))
            }
            ApfChoiceChip("JSON", json, true, modifier = Modifier.testTag("dev:diagnostics:json")) { json = !json }
            SelectionContainer {
                Text(if (json) diagnostics.reportJson(version, state) else diagnostics.report(version, state),
                    modifier = Modifier.testTag("dev:diagnostics:report"))
            }
        }
    }
}
