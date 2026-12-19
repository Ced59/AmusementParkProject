package apf.mobile.presentation.features.downloads

import apf.mobile.application.OfflineInstalledRefusal
import apf.mobile.domain.VisitTarget
import apf.mobile.presentation.features.visit.VisitSessionStateHolder
import apf.mobile.presentation.designsystem.components.*
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import apf.mobile.resources.*
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun PilotInstalledPanel(holder: PilotInstalledStateHolder) {
    val state by holder.state.collectAsState()
    // IMP-027: local visit session for the exact verified park, when the
    // pilot composition supplies the port. Created here, owned by this
    // panel's scope; the catalogue below only renders it.
    val visitScope = rememberCoroutineScope()
    val visitHolder = remember(holder, visitScope) {
        holder.visitSessions?.let { VisitSessionStateHolder(it, VisitTarget.park(holder.parkId), visitScope) }
    }
    DisposableEffect(visitHolder) { onDispose { visitHolder?.close() } }

    ApfPanel(Modifier.testTag("pilot:installed")) {
        ApfHeading(stringResource(Res.string.pilot_my_downloads))
        Text(holder.parkName, style = MaterialTheme.typography.titleMedium)
        state.summary?.let { verified ->
            // Verified under a fresh proof or a valid visit lease; never shown as up to date.
            Column(Modifier.testTag("pilot:local-summary"), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(verified.name, style = MaterialTheme.typography.titleMedium)
                ApfStatus(stringResource(Res.string.pilot_summary_checked))
                Text(stringResource(Res.string.pilot_language))
                Text(stringResource(Res.string.pilot_expiry, verified.expiresAtUtc))
                Text(stringResource(Res.string.pilot_summary_counts, verified.zoneCount, verified.itemCount))
                if (verified.items.isNotEmpty()) PilotLocalCatalog(verified, visitHolder)
            }
        }
        state.installed?.let { copy ->
            if (copy.cleanupPending) {
                PilotStatus(PilotUiStatus.CLEANUP_PENDING)
            } else {
                Text(stringResource(Res.string.pilot_language))
                Text(stringResource(Res.string.pilot_expiry, copy.expiresAtUtc))
                ApfStatus(when {
                    copy.usable -> stringResource(Res.string.pilot_offline_until, copy.expiresAtUtc)
                    copy.refusal == OfflineInstalledRefusal.EXPIRED ->
                        stringResource(Res.string.pilot_copy_expired, copy.expiresAtUtc)
                    copy.refusal == OfflineInstalledRefusal.WITHDRAWN -> stringResource(Res.string.pilot_copy_withdrawn)
                    copy.refusal == OfflineInstalledRefusal.RECONNECT -> stringResource(Res.string.pilot_copy_reconnect)
                    copy.refusal == OfflineInstalledRefusal.CLOCK -> stringResource(Res.string.pilot_copy_clock)
                    else -> stringResource(Res.string.pilot_copy_unavailable)
                })
            }
            if (copy.usable && !copy.cleanupPending && !state.confirm) {
                ApfAction(stringResource(Res.string.pilot_open_local), !state.busy, holder::open,
                    modifier = Modifier.fillMaxWidth().testTag("pilot:open"))
            }
            ApfAction(stringResource(if (copy.cleanupPending) Res.string.retry else Res.string.pilot_remove),
                !state.busy, holder::requestRemoval, primary = false, modifier = Modifier.testTag("pilot:remove"))
            if (state.confirm) {
                Text(stringResource(if (copy.cleanupPending) Res.string.pilot_cleanup_pending else Res.string.pilot_remove_hint))
                ApfAction(stringResource(Res.string.management_confirm), !state.busy, holder::confirmRemoval,
                    modifier = Modifier.testTag("pilot:confirm-remove"))
                ApfAction(stringResource(Res.string.management_cancel), !state.busy, holder::cancelRemoval, primary = false)
            }
        }
        ApfAction(stringResource(Res.string.refresh_catalog), !state.busy, holder::refresh,
            primary = false, modifier = Modifier.testTag("pilot:refresh"))
        if (state.busy) ApfLoading(stringResource(Res.string.loading))
        state.status?.let { if (it != PilotUiStatus.CLEANUP_PENDING || state.installed?.cleanupPending != true) PilotStatus(it) }
    }
}
