package apf.mobile.presentation.features.downloads

import apf.mobile.presentation.designsystem.components.*
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import apf.mobile.application.*
import apf.mobile.resources.*
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun PilotInstalledPanel(downloads: OfflineDownloads) {
    var installed by remember(downloads) { mutableStateOf<OfflineInstalledCopy?>(null) }
    var summary by remember(downloads) { mutableStateOf<OfflineParkSummary?>(null) }
    var confirm by remember(downloads) { mutableStateOf(false) }
    var busy by remember(downloads) { mutableStateOf(false) }
    var status by remember(downloads) { mutableStateOf<PilotUiStatus?>(null) }
    val scope = rememberCoroutineScope()

    ApfPanel(Modifier.testTag("pilot:installed")) {
        ApfHeading(stringResource(Res.string.pilot_my_downloads))
        Text(downloads.parkName, style = MaterialTheme.typography.titleMedium)
        summary?.let { verified ->
            // Point-in-time summary only; no retained authorization or visit session.
            // Refresh clears it and a subsequent open revalidates the installed copy.
            Column(Modifier.testTag("pilot:local-summary"), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(verified.name, style = MaterialTheme.typography.titleMedium)
                ApfStatus(stringResource(Res.string.pilot_summary_checked))
                Text(stringResource(Res.string.pilot_language))
                Text(stringResource(Res.string.pilot_expiry, verified.expiresAtUtc))
                Text(stringResource(Res.string.pilot_summary_counts, verified.zoneCount, verified.itemCount))
            }
        }
        installed?.let { copy ->
            if (copy.cleanupPending) {
                PilotStatus(PilotUiStatus.CLEANUP_PENDING)
            } else {
                Text(stringResource(Res.string.pilot_language))
                Text(stringResource(Res.string.pilot_expiry, copy.expiresAtUtc))
                ApfStatus(stringResource(if (copy.usable) Res.string.pilot_copy_checked else Res.string.pilot_copy_unavailable))
            }
            if (copy.usable && !copy.cleanupPending && !confirm) {
                ApfAction(stringResource(Res.string.pilot_open_local), !busy, {
                    busy = true
                    confirm = false
                    summary = null
                    installed = null // the exact selection is consumed even on error
                    status = null
                    scope.launch {
                        try {
                            when (val result = downloads.openInstalled(copy)) {
                                is CatalogResult.Data -> summary = result.value
                                else -> status = PilotUiStatus.FAILED
                            }
                        } finally { busy = false }
                    }
                }, modifier = Modifier.fillMaxWidth().testTag("pilot:open"))
            }
            ApfAction(stringResource(if (copy.cleanupPending) Res.string.retry else Res.string.pilot_remove), !busy, { confirm = true },
                primary = false, modifier = Modifier.testTag("pilot:remove"))
            if (confirm) {
                Text(stringResource(if (copy.cleanupPending) Res.string.pilot_cleanup_pending else Res.string.pilot_remove_hint))
                ApfAction(stringResource(Res.string.management_confirm), !busy, {
                    busy = true
                    confirm = false
                    scope.launch {
                        try {
                            when (val result = downloads.remove(copy)) {
                                is CatalogResult.Data -> {
                                    installed = null
                                    status = if (result.value) PilotUiStatus.CLEANUP_PENDING else PilotUiStatus.REMOVED
                                    if (result.value) {
                                        // Obtain a new exact confirmation, never reuse the detached copy.
                                        val refreshed = downloads.installed()
                                        if (refreshed is CatalogResult.Data) installed = refreshed.value
                                    }
                                }
                                else -> { installed = null; status = PilotUiStatus.FAILED }
                            }
                        } finally { busy = false }
                    }
                }, modifier = Modifier.testTag("pilot:confirm-remove"))
                ApfAction(stringResource(Res.string.management_cancel), !busy, { confirm = false }, primary = false)
            }
        }
        ApfAction(stringResource(Res.string.refresh_catalog), !busy, {
            busy = true
            confirm = false
            installed = null
            summary = null
            status = null
            scope.launch {
                try {
                    when (val result = downloads.installed()) {
                        is CatalogResult.Data -> {
                            installed = result.value
                            if (result.value == null) status = PilotUiStatus.NO_COPY
                        }
                        else -> status = PilotUiStatus.FAILED
                    }
                } finally { busy = false }
            }
        }, primary = false, modifier = Modifier.testTag("pilot:refresh"))
        if (busy) ApfLoading(stringResource(Res.string.loading))
        status?.let { if (it != PilotUiStatus.CLEANUP_PENDING || installed?.cleanupPending != true) PilotStatus(it) }
    }
}
