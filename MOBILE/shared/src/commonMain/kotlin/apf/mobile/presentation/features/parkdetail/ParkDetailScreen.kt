package apf.mobile.presentation.features.parkdetail

import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import apf.mobile.application.CatalogResult
import apf.mobile.application.Environment
import apf.mobile.application.OfflineDownloads
import apf.mobile.presentation.features.downloads.PilotDownloadPanel
import apf.mobile.presentation.features.downloads.PilotDownloadStateHolder
import apf.mobile.presentation.designsystem.components.*
import apf.mobile.presentation.designsystem.theme.apfColors
import apf.mobile.presentation.features.parkdetail.components.ParkHero
import apf.mobile.presentation.features.catalog.components.*
import apf.mobile.resources.*
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun ParkDetailScreen(
    environment: Environment, version: String, uiState: ParkDetailUiState,
    listState: LazyListState, onBack: () -> Unit, onRetry: () -> Unit,
    pilot: OfflineDownloads? = null,
) {
    val detail = uiState.detail
    val busy = uiState.busy
    // Route owns the transfer even when its LazyColumn item is not composed.
    val eligible = pilot?.takeIf { environment == Environment.DEV && it.parkId == uiState.parkId }
    val scope = rememberCoroutineScope()
    val downloadHolder = remember(eligible, uiState.parkId, scope) {
        eligible?.let { PilotDownloadStateHolder(it, scope) }
    }
    DisposableEffect(downloadHolder) { onDispose { downloadHolder?.close() } }
    CatalogFrame(environment, version, listState) {
        item { ApfAction(stringResource(Res.string.back), true, onBack, primary = false, modifier = Modifier.testTag("catalog:back")) }
        if (busy) item { ApfLoading(stringResource(Res.string.loading)) }
        when (val item = detail) {
            is CatalogResult.Data -> {
                val park = item.value
                item { CatalogFreshness(item.fallback, busy, onRetry) }
                item { ParkHero(park.park.name, park.park.location) }
                item {
                    ApfPanel {
                        ApfHeading(stringResource(Res.string.discover))
                        // Lot 2 dressing: the mockups' label/figure rows.
                        // A count row exists only when its count exists
                        // (non-null), exactly as the plain lines before.
                        var separated = false
                        park.attractions?.let {
                            ApfStatRow(stringResource(Res.string.stat_attractions), it.toString(), separated = separated)
                            separated = true
                        }
                        park.shows?.let {
                            ApfStatRow(stringResource(Res.string.stat_shows), it.toString(), separated = separated)
                            separated = true
                        }
                        park.restaurants?.let {
                            ApfStatRow(stringResource(Res.string.stat_restaurants), it.toString(), separated = separated)
                            separated = true
                        }
                        park.shops?.let {
                            ApfStatRow(stringResource(Res.string.stat_shops), it.toString(), separated = separated)
                            separated = true
                        }
                        if (listOf(park.attractions, park.shows, park.restaurants, park.shops).all { it == null })
                            ApfStatus(stringResource(Res.string.no_stats))
                    }
                }
                if (downloadHolder != null && eligible?.parkId == park.park.id)
                    item { PilotDownloadPanel(downloadHolder) }
                item { Text(stringResource(Res.string.source), style = MaterialTheme.typography.labelMedium, color = apfColors.muted) }
            }
            null -> Unit
            else -> item { ApfStatus(catalogMessage(item), error = true); ApfAction(stringResource(Res.string.retry), !busy, onRetry) }
        }
    }
}
