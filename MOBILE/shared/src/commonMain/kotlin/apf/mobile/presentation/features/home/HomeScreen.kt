package apf.mobile.presentation.features.home

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import apf.mobile.application.Environment
import apf.mobile.presentation.designsystem.components.*
import apf.mobile.resources.*
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun HomeScreen(environment: Environment, version: String, onboarding: Boolean,
                        onDismiss: () -> Unit, onExplore: () -> Unit,
                        visitSection: @Composable () -> Unit = {}) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)) {
        ApfHeading("Amusement Parks Fun", major = true)
        if (environment != Environment.PRODUCTION)
            ApfStatusChip("APF " + environment.label + if (version.isBlank()) "" else " · $version")
        // IMP-028: the home screen prioritizes resuming an open visit. The
        // shell composes the field dashboard into this slot; it renders
        // nothing when no session is open, and the home screen itself
        // knows nothing about sessions or packs.
        // Train 0.3 lot 3: the same slot carries the visit entry panel
        // when no visit exists (installed park → start, no park →
        // install), and the unbuilt « coming next » panel that used to
        // announce Visit and Passport here is gone — a feature is only
        // announced once it exists (Passport returns with the V1 train).
        visitSection()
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
    }
}
