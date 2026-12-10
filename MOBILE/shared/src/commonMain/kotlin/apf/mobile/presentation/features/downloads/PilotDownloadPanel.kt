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
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun PilotDownloadPanel(holder: PilotDownloadStateHolder) {
    val state by holder.state.collectAsState()
    ApfPanel(Modifier.testTag("pilot:download")) {
        ApfHeading(stringResource(Res.string.pilot_download_title))
        Text(stringResource(Res.string.pilot_download_hint))
        if (state.offer == null && !state.busy) {
            ApfAction(stringResource(Res.string.pilot_check), true, holder::inspect,
                modifier = Modifier.fillMaxWidth().testTag("pilot:check"))
        }
        state.offer?.let { current ->
            Text(stringResource(Res.string.pilot_language))
            Text(stringResource(Res.string.pilot_sizes, kib(current.transferBytes), kib(current.requiredFreeBytes)))
            Text(stringResource(Res.string.pilot_expiry, current.expiresAtUtc))
            if (current.credits.isNotEmpty()) {
                Text(stringResource(Res.string.pilot_credits), style = MaterialTheme.typography.titleSmall)
                current.credits.forEach { Text(it, style = MaterialTheme.typography.bodySmall) }
            }
            ApfChoiceChip(stringResource(Res.string.pilot_allow_metered), state.allowMetered, !state.busy) { holder.toggleMetered() }
            ApfAction(stringResource(Res.string.pilot_confirm), !state.busy, holder::confirm,
                modifier = Modifier.fillMaxWidth().testTag("pilot:confirm"))
            if (!state.busy) ApfAction(stringResource(Res.string.management_cancel), true, holder::cancelOffer, primary = false)
        }
        if (state.busy) {
            when (val current = state.phase) {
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
            ApfAction(stringResource(Res.string.pilot_pause), true, holder::pause, primary = false,
                modifier = Modifier.testTag("pilot:pause"))
        }
        state.status?.let { PilotStatus(it) }
    }
}

private fun kib(bytes: Long): String = ((bytes.coerceAtLeast(0) + 1023) / 1024).toString()
