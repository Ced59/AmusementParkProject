package apf.mobile.presentation.features.visit

import apf.mobile.presentation.designsystem.components.*
import apf.mobile.resources.*
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import org.jetbrains.compose.resources.stringResource

/**
 * Home entry point to the local visit (train 0.3 lot 3): the panel the
 * field dashboard leaves the home slot to when no visit exists — see
 * [visitHomeSection] for the exact split. It only ever offers actions
 * that land on a real surface:
 *
 * - START names the installed park and its « Start the visit » action
 *   navigates to « Moi », where the downloads surface opens that
 *   park's verified local catalogue — the one place a new session
 *   starts (IMP-027), with the session panel at its top. Nothing is
 *   created from Home: starting stays an explicit tap on the verified
 *   catalogue, exactly as before.
 * - INSTALL states plainly that a park must be installed first and
 *   leads to the explorer, whose public park page carries the
 *   download panel for the pilot park.
 *
 * Like the dashboard, every (re)appearance reloads the session if
 * needed and re-reads the pack state, so a download, removal or expiry
 * that happened elsewhere in the shell never leaves a stale offer on
 * Home. Everything here is local: no network state is read or shown.
 */
@Composable
internal fun VisitHomePanel(
    holder: VisitDashboardStateHolder,
    onStartVisit: () -> Unit,
    onExplore: () -> Unit,
) {
    val sessionHolder = holder.sessionHolder ?: return
    val sessionState by sessionHolder.state.collectAsState()
    val dashboard by holder.state.collectAsState()
    LaunchedEffect(holder) { holder.load(); holder.refreshPack() }
    when (visitHomeSection(sessionState, dashboard)) {
        VisitHomeSection.START -> ApfPanel(Modifier.testTag("visit:home")) {
            ApfHeading(stringResource(Res.string.visit_title))
            Text(holder.parkName, style = MaterialTheme.typography.titleMedium)
            Text(stringResource(
                Res.string.pilot_offline_until, dashboard.packExpiresAtUtc.orEmpty()))
            ApfAction(stringResource(Res.string.visit_start), true, onStartVisit,
                modifier = Modifier.fillMaxWidth().testTag("visit:home-start"))
        }
        VisitHomeSection.INSTALL -> ApfPanel(Modifier.testTag("visit:home")) {
            ApfHeading(stringResource(Res.string.visit_title))
            Text(stringResource(Res.string.visit_home_install))
            ApfAction(stringResource(Res.string.explore), true, onExplore,
                modifier = Modifier.fillMaxWidth().testTag("visit:home-explore"))
        }
        VisitHomeSection.DASHBOARD, VisitHomeSection.NONE -> Unit
    }
}
