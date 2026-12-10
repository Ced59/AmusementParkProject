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
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

/** Real user flow. No fixture, arbitrary URL, file path or runtime key entry.
 * The composition is available only for an explicitly provisioned Dev pilot.
 */
@Composable
internal fun PilotDownloadPanel(downloads: OfflineDownloads) {
    var offer by remember(downloads) { mutableStateOf<OfflineDownloadOffer?>(null) }
    var busy by remember(downloads) { mutableStateOf(false) }
    var allowMetered by remember(downloads) { mutableStateOf(false) }
    var status by remember(downloads) { mutableStateOf<PilotUiStatus?>(null) }
    var job by remember(downloads) { mutableStateOf<Job?>(null) }
    val transfer = remember(downloads) { MutableStateFlow<OfflineDownloadProgress?>(null) }
    val phase by transfer.collectAsState()
    val scope = rememberCoroutineScope()

    ApfPanel(Modifier.testTag("pilot:download")) {
        ApfHeading(stringResource(Res.string.pilot_download_title))
        Text(stringResource(Res.string.pilot_download_hint))
        if (offer == null && !busy) {
            ApfAction(stringResource(Res.string.pilot_check), true, {
                busy = true
                status = null
                allowMetered = false
                job = scope.launch {
                    try {
                        when (val result = downloads.inspect()) {
                            is CatalogResult.Data -> {
                                offer = result.value
                                if (result.value == null) status = PilotUiStatus.UNAVAILABLE
                            }
                            else -> status = PilotUiStatus.FAILED
                        }
                    } catch (cancelled: CancellationException) {
                        status = PilotUiStatus.PAUSED
                        throw cancelled
                    } finally { busy = false }
                }
            }, modifier = Modifier.fillMaxWidth().testTag("pilot:check"))
        }
        offer?.let { current ->
            Text(stringResource(Res.string.pilot_language))
            Text(stringResource(Res.string.pilot_sizes,
                kib(current.transferBytes), kib(current.requiredFreeBytes)))
            Text(stringResource(Res.string.pilot_expiry, current.expiresAtUtc))
            if (current.credits.isNotEmpty()) {
                Text(stringResource(Res.string.pilot_credits), style = MaterialTheme.typography.titleSmall)
                current.credits.forEach { Text(it, style = MaterialTheme.typography.bodySmall) }
            }
            ApfChoiceChip(stringResource(Res.string.pilot_allow_metered), allowMetered, !busy) {
                allowMetered = !allowMetered
            }
            ApfAction(stringResource(Res.string.pilot_confirm), !busy, {
                val metered = allowMetered
                busy = true
                status = null
                transfer.value = OfflineDownloadProgress.Checking
                job = scope.launch {
                    try {
                        status = when (downloads.download(current, metered) { transfer.value = it }) {
                            is CatalogResult.Data -> PilotUiStatus.INSTALLED
                            else -> PilotUiStatus.FAILED
                        }
                    } catch (cancelled: CancellationException) {
                        status = PilotUiStatus.PAUSED
                        throw cancelled
                    } finally {
                        offer = null // one consent, even after failure or pause
                        busy = false
                        transfer.value = null
                    }
                }
            }, modifier = Modifier.fillMaxWidth().testTag("pilot:confirm"))
            if (!busy) ApfAction(stringResource(Res.string.management_cancel), true, {
                offer = null
                allowMetered = false
            }, primary = false)
        }
        if (busy) {
            when (val current = phase) {
                is OfflineDownloadProgress.Transferring -> {
                    LinearProgressIndicator(
                        progress = { (current.verifiedBytes.toDouble() / current.totalBytes.coerceAtLeast(1)).toFloat().coerceIn(0f, 1f) },
                        modifier = Modifier.fillMaxWidth(),
                    )
                    ApfStatus(stringResource(Res.string.pilot_progress, kib(current.verifiedBytes), kib(current.totalBytes)))
                }
                OfflineDownloadProgress.Verifying -> ApfLoading(stringResource(Res.string.pilot_verifying))
                OfflineDownloadProgress.Installing -> ApfLoading(stringResource(Res.string.pilot_installing))
                else -> ApfLoading(stringResource(Res.string.loading))
            }
            ApfAction(stringResource(Res.string.pilot_pause), true, { job?.cancel() }, primary = false,
                modifier = Modifier.testTag("pilot:pause"))
        }
        status?.let { PilotStatus(it) }
    }
}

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

private enum class PilotUiStatus { UNAVAILABLE, FAILED, PAUSED, INSTALLED, NO_COPY, REMOVED, CLEANUP_PENDING }

@Composable
private fun PilotStatus(status: PilotUiStatus) {
    val label = when (status) {
        PilotUiStatus.UNAVAILABLE -> Res.string.pilot_unavailable
        PilotUiStatus.FAILED -> Res.string.pilot_failed
        PilotUiStatus.PAUSED -> Res.string.pilot_paused
        PilotUiStatus.INSTALLED -> Res.string.pilot_installed
        PilotUiStatus.NO_COPY -> Res.string.pilot_no_copy
        PilotUiStatus.REMOVED -> Res.string.pilot_removed
        PilotUiStatus.CLEANUP_PENDING -> Res.string.pilot_cleanup_pending
    }
    ApfStatus(stringResource(label), error = status == PilotUiStatus.FAILED)
}

private fun kib(bytes: Long): String = ((bytes.coerceAtLeast(0) + 1023) / 1024).toString()
