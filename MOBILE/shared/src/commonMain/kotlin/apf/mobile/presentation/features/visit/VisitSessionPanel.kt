package apf.mobile.presentation.features.visit

import apf.mobile.application.VisitStorageBlockReason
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
 * Local visit session panel (IMP-027). Two surfaces share the same holder
 * instance (owned by `PilotInstalledStateHolder`):
 * - the verified local catalogue (default): no session yet shows one
 *   explicit « start » tap only, nothing is ever created automatically —
 *   starting a NEW session is the only action gated on the verified pack;
 * - the downloads panel with [existingOnly]: an EXISTING persisted session
 *   stays reachable — recover, pause, resume, finish, or activate a
 *   recovered draft — even when the pack has expired or been removed and
 *   no pack summary can be opened. With no existing session it renders
 *   nothing at all: no start is offered outside the verified catalogue.
 * A session recovered at load (for example after a process kill) is shown
 * with its park, local date and state. GPS is never used here: it is not
 * proof of a visit.
 */
@Composable
internal fun VisitSessionPanel(holder: VisitSessionStateHolder, parkName: String,
                               existingOnly: Boolean = false) {
    val state by holder.state.collectAsState()
    LaunchedEffect(holder) { holder.load() }
    // IMP-031: finishing a visit is always confirmed explicitly first —
    // the finish action only opens this confirmation, on every surface.
    var pendingFinish by remember { mutableStateOf(false) }
    // Recovery surface: nothing persisted (and no load failure to report)
    // means no panel — in particular never a « start » for a new session.
    // The IMP-032 protected state is the exception: it must stay visible
    // on every surface, it IS the explanation of where the visits went.
    if (existingOnly && state.session == null && !state.failed && state.storageBlockReason == null) return
    ApfPanel(Modifier.testTag("visit:panel")) {
        ApfHeading(stringResource(Res.string.visit_title))
        Text(parkName, style = MaterialTheme.typography.titleMedium)
        // IMP-032 (MOB-VIS-08, UX-SYS-05): the session database could not
        // be opened safely and was left strictly untouched. Only the
        // explanation and its recovery path are shown — no session, no
        // action, and above all no reset: the data is preserved, not lost.
        val blockReason = state.storageBlockReason
        if (blockReason != null) {
            Column(Modifier.testTag("visit:storage-blocked")) {
                ApfStatus(stringResource(Res.string.visit_storage_blocked_title))
                Text(stringResource(when (blockReason) {
                    VisitStorageBlockReason.NEWER_SCHEMA -> Res.string.visit_storage_blocked_newer
                    VisitStorageBlockReason.DAMAGED -> Res.string.visit_storage_blocked_damaged
                }))
            }
        }
        val session = if (blockReason == null) state.session else null
        if (session == null) {
            // Never a start while storage is blocked: it would refuse,
            // and the protected state above is the whole panel then.
            if (blockReason == null && state.loaded && !state.busy && !existingOnly) {
                ApfAction(stringResource(Res.string.visit_start), true, holder::start,
                    modifier = Modifier.fillMaxWidth().testTag("visit:start"))
            }
        } else {
            Text(stringResource(Res.string.visit_date, session.localDate),
                modifier = Modifier.testTag("visit:date"))
            // Lot 2 dressing: the state is the mockups' coloured tag chip.
            VisitStateChip(session.state)
            // IMP-031: forgotten-visit reminder — an open visit started
            // on an earlier local day is still open. A gentle, visible
            // invitation to resume or finish it; nothing is ever closed
            // or switched automatically (MOB-VIS-06).
            if (state.forgottenVisitReminder) {
                Column(Modifier.testTag("visit:reminder")) {
                    ApfStatus(stringResource(Res.string.visit_reminder, session.localDate))
                }
            }
            // IMP-029: total of committed ride occurrences of this session.
            // Lot 2 dressing: the mockups' label/figure stat row.
            if (state.rideCount > 0) {
                ApfStatRow(stringResource(Res.string.stat_rides), state.rideCount.toString(),
                    modifier = Modifier.testTag("visit:rides-count"))
            }
            when (session.state) {
                VisitSessionState.DRAFT -> ApfAction(stringResource(Res.string.visit_start),
                    !state.busy, holder::start, modifier = Modifier.testTag("visit:start"))
                VisitSessionState.ACTIVE -> {
                    // Lot 2 dressing: the mockups' side-by-side pair —
                    // pause secondary, finish as the primary action.
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ApfAction(stringResource(Res.string.visit_pause), !state.busy, holder::pause,
                            primary = false, modifier = Modifier.weight(1f).testTag("visit:pause"))
                        ApfAction(stringResource(Res.string.visit_finish), !state.busy,
                            { pendingFinish = true },
                            modifier = Modifier.weight(1f).testTag("visit:finish"))
                    }
                }
                VisitSessionState.PAUSED -> {
                    ApfAction(stringResource(Res.string.visit_resume), !state.busy, holder::resume,
                        modifier = Modifier.testTag("visit:resume"))
                    ApfAction(stringResource(Res.string.visit_finish), !state.busy,
                        { pendingFinish = true },
                        primary = false, modifier = Modifier.testTag("visit:finish"))
                }
                VisitSessionState.FINISHED -> Unit
            }
        }
        if (state.busy) ApfLoading(stringResource(Res.string.loading))
        if (state.failed) ApfStatus(stringResource(Res.string.visit_failed))
    }
    if (pendingFinish) {
        AlertDialog(
            onDismissRequest = { pendingFinish = false },
            modifier = Modifier.testTag("visit:finish-confirm"),
            title = { Text(stringResource(Res.string.visit_finish)) },
            text = { Text(stringResource(Res.string.visit_finish_confirm_text)) },
            confirmButton = {
                ApfAction(stringResource(Res.string.visit_finish), true, {
                    pendingFinish = false
                    holder.finish()
                }, modifier = Modifier.testTag("visit:finish-confirm-action"))
            },
            dismissButton = {
                ApfAction(stringResource(Res.string.visit_entry_cancel), true,
                    { pendingFinish = false }, primary = false,
                    modifier = Modifier.testTag("visit:finish-cancel"))
            })
    }
}
