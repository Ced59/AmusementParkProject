package apf.mobile.presentation.features.visit

import apf.mobile.domain.VisitSessionState
import apf.mobile.presentation.designsystem.components.*
import apf.mobile.resources.*
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.stringResource

/**
 * Field dashboard card on the home screen (IMP-028, UX-VIS-09 / UX-APP-02).
 * Shown while a session is open, while its load failed, or while the
 * recap of a visit just finished from here awaits dismissal (IMP-031):
 * the visit's own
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
    // IMP-031 review: a just-finished visit has no open session, but
    // its recap must still render here — without this, finishing from
    // Home would make the card vanish with no summary at all.
    if (session == null && !sessionState.failed && sessionState.recap == null) return
    // IMP-031: finishing from the dashboard is confirmed explicitly
    // first, exactly like on the session panel — one rule, every surface.
    var pendingFinish by remember { mutableStateOf(false) }
    ApfPanel(Modifier.testTag("visit:dashboard")) {
        ApfHeading(stringResource(Res.string.visit_title))
        Text(holder.parkName, style = MaterialTheme.typography.titleMedium)
        if (session != null) {
            Text(stringResource(Res.string.visit_date, session.localDate),
                modifier = Modifier.testTag("visit:dashboard-date"))
            // Lot 2 dressing: the state is the mockups' coloured tag chip.
            VisitStateChip(session.state)
            // IMP-031: forgotten-visit reminder on the home surface —
            // the first thing seen when the app opens. Gentle and
            // visible; nothing is closed automatically (MOB-VIS-06).
            if (sessionState.forgottenVisitReminder) {
                Column(Modifier.testTag("visit:dashboard-reminder")) {
                    ApfStatus(stringResource(Res.string.visit_reminder, session.localDate))
                }
            }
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
            // Lot 2 dressing: the home card of the mockups carries the
            // committed ride total as a label/figure stat row.
            if (sessionState.rideCount > 0) {
                ApfStatRow(stringResource(Res.string.stat_rides), sessionState.rideCount.toString(),
                    modifier = Modifier.testTag("visit:dashboard-rides-count"))
            }
            when (session.state) {
                VisitSessionState.DRAFT -> ApfAction(stringResource(Res.string.visit_start),
                    !sessionState.busy, sessionHolder::start,
                    primary = false, modifier = Modifier.testTag("visit:dashboard-start"))
                VisitSessionState.ACTIVE -> {
                    // Lot 2 dressing: the mockups' side-by-side pair —
                    // pause secondary, finish as the primary action.
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ApfAction(stringResource(Res.string.visit_pause), !sessionState.busy, sessionHolder::pause,
                            primary = false, modifier = Modifier.weight(1f).testTag("visit:dashboard-pause"))
                        ApfAction(stringResource(Res.string.visit_finish), !sessionState.busy,
                            { pendingFinish = true },
                            modifier = Modifier.weight(1f).testTag("visit:dashboard-finish"))
                    }
                }
                VisitSessionState.PAUSED -> {
                    ApfAction(stringResource(Res.string.visit_resume), !sessionState.busy, sessionHolder::resume,
                        primary = false, modifier = Modifier.testTag("visit:dashboard-resume"))
                    ApfAction(stringResource(Res.string.visit_finish), !sessionState.busy,
                        { pendingFinish = true },
                        primary = false, modifier = Modifier.testTag("visit:dashboard-finish"))
                }
                VisitSessionState.FINISHED -> Unit
            }
        }
        // IMP-031 review: the end-of-visit recap is rendered on this
        // surface too (the same block as the carnet's), with its
        // reopen and dismiss actions — a finish confirmed from Home
        // shows its summary here instead of the card just vanishing.
        // On failure the holder sets no recap, so a failed finish
        // keeps the visit card and its failure status, unchanged.
        sessionState.recap?.let { recap -> VisitRecapBlock(sessionHolder, recap) }
        if (sessionState.busy) ApfLoading(stringResource(Res.string.loading))
        if (sessionState.failed) ApfStatus(stringResource(Res.string.visit_failed))
    }
    if (pendingFinish) {
        AlertDialog(
            onDismissRequest = { pendingFinish = false },
            modifier = Modifier.testTag("visit:dashboard-finish-confirm"),
            title = { Text(stringResource(Res.string.visit_finish)) },
            text = { Text(stringResource(Res.string.visit_finish_confirm_text)) },
            confirmButton = {
                ApfAction(stringResource(Res.string.visit_finish), true, {
                    pendingFinish = false
                    sessionHolder.finish()
                }, modifier = Modifier.testTag("visit:dashboard-finish-confirm-action"))
            },
            dismissButton = {
                ApfAction(stringResource(Res.string.visit_entry_cancel), true,
                    { pendingFinish = false }, primary = false,
                    modifier = Modifier.testTag("visit:dashboard-finish-cancel"))
            })
    }
}
