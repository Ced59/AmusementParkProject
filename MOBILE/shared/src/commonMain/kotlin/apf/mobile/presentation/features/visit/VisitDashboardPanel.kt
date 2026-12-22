package apf.mobile.presentation.features.visit

import apf.mobile.domain.VisitSessionState
import apf.mobile.presentation.designsystem.components.*
import apf.mobile.resources.*
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import org.jetbrains.compose.resources.stringResource

/**
 * Field dashboard card on the home screen (IMP-028, UX-VIS-09 / UX-APP-02).
 * Shown only while a session is open (or its load failed): the visit's own
 * park — distinct from any park browsed elsewhere — its local date and
 * state, the locally read pack state, and the main one-handed actions.
 * « Open the visit » is the one-gesture resume path: it lands on the
 * downloads surface where the same session holder drives the recovery
 * panel and the local catalogue (map/list). Pause, resume, start of a
 * recovered draft and finish act directly on the shared holder, so every
 * surface stays in sync. Everything here is local: fully usable in the
 * sun (existing high-contrast theme, full-width targets) and offline.
 * With no open session the card renders nothing at all — the home screen
 * never offers to create a session outside the verified catalogue.
 */
@Composable
internal fun VisitDashboardPanel(holder: VisitDashboardStateHolder, onOpenVisit: () -> Unit) {
    val sessionHolder = holder.sessionHolder ?: return
    val sessionState by sessionHolder.state.collectAsState()
    val dashboard by holder.state.collectAsState()
    // Every (re)appearance of the dashboard reloads the session if
    // needed and re-reads the pack state: a download, removal or expiry
    // that happened elsewhere in the shell must not leave a stale
    // snapshot on Home (IMP-028 review).
    LaunchedEffect(holder) { holder.load(); holder.refreshPack() }
    val session = sessionState.session
    if (session == null && !sessionState.failed) return
    ApfPanel(Modifier.testTag("visit:dashboard")) {
        ApfHeading(stringResource(Res.string.visit_title))
        Text(holder.parkName, style = MaterialTheme.typography.titleMedium)
        if (session != null) {
            Text(stringResource(Res.string.visit_date, session.localDate),
                modifier = Modifier.testTag("visit:dashboard-date"))
            ApfStatus(stringResource(when (session.state) {
                VisitSessionState.DRAFT -> Res.string.visit_state_draft
                VisitSessionState.ACTIVE -> Res.string.visit_state_active
                VisitSessionState.PAUSED -> Res.string.visit_state_paused
                VisitSessionState.FINISHED -> Res.string.visit_state_finished
            }))
        }
        when (dashboard.packState) {
            VisitPackState.READY -> Text(stringResource(
                Res.string.pilot_offline_until, dashboard.packExpiresAtUtc.orEmpty()))
            VisitPackState.ABSENT -> Text(stringResource(Res.string.visit_pack_none))
            VisitPackState.UNAVAILABLE -> ApfStatus(stringResource(Res.string.pilot_copy_unavailable))
            VisitPackState.UNKNOWN -> Unit
        }
        ApfAction(stringResource(Res.string.visit_open), true, onOpenVisit,
            modifier = Modifier.fillMaxWidth().testTag("visit:dashboard-open"))
        if (session != null) {
            when (session.state) {
                VisitSessionState.DRAFT -> ApfAction(stringResource(Res.string.visit_start),
                    !sessionState.busy, sessionHolder::start,
                    primary = false, modifier = Modifier.testTag("visit:dashboard-start"))
                VisitSessionState.ACTIVE -> {
                    ApfAction(stringResource(Res.string.visit_pause), !sessionState.busy, sessionHolder::pause,
                        primary = false, modifier = Modifier.testTag("visit:dashboard-pause"))
                    ApfAction(stringResource(Res.string.visit_finish), !sessionState.busy, sessionHolder::finish,
                        primary = false, modifier = Modifier.testTag("visit:dashboard-finish"))
                }
                VisitSessionState.PAUSED -> {
                    ApfAction(stringResource(Res.string.visit_resume), !sessionState.busy, sessionHolder::resume,
                        primary = false, modifier = Modifier.testTag("visit:dashboard-resume"))
                    ApfAction(stringResource(Res.string.visit_finish), !sessionState.busy, sessionHolder::finish,
                        primary = false, modifier = Modifier.testTag("visit:dashboard-finish"))
                }
                VisitSessionState.FINISHED -> Unit
            }
        }
        if (sessionState.busy) ApfLoading(stringResource(Res.string.loading))
        if (sessionState.failed) ApfStatus(stringResource(Res.string.visit_failed))
    }
}
