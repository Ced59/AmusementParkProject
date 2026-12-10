package apf.mobile.presentation.features.home

import apf.mobile.presentation.designsystem.components.*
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
import apf.mobile.resources.*
import org.jetbrains.compose.resources.stringResource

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
