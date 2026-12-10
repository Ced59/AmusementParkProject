package apf.mobile.presentation.features.parkdetail

import apf.mobile.presentation.designsystem.theme.*
import apf.mobile.presentation.designsystem.components.*
import apf.mobile.presentation.features.catalog.components.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.foundation.isSystemInDarkTheme
import apf.mobile.application.LocalPreferences
import apf.mobile.application.LocalDiagnostics
import apf.mobile.application.DiagnosticContext
import apf.mobile.application.DiagnosticDeviceProbe
import apf.mobile.application.PackRecipeProbe
import apf.mobile.application.Appearance
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import apf.mobile.application.CatalogResult
import apf.mobile.application.BrowseParks
import androidx.compose.ui.platform.testTag
import apf.mobile.application.Environment
import apf.mobile.domain.ParkPage
import apf.mobile.domain.ParkDetail
import apf.mobile.application.ensureAnonymousIdentity
import kotlinx.coroutines.flow.collect
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.ui.platform.LocalFocusManager
import apf.mobile.resources.*
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun ParkDetailScreen(
    environment: Environment, version: String, uiState: ParkDetailUiState,
    listState: LazyListState, onBack: () -> Unit, onRetry: () -> Unit,
) {
    val detail = uiState.detail
    val busy = uiState.busy
    CatalogFrame(environment, version, listState) {
        item { ApfAction(stringResource(Res.string.back), true, onBack, primary = false, modifier = Modifier.testTag("catalog:back")) }
        if (busy) item { ApfLoading(stringResource(Res.string.loading)) }
        when (val item = detail) {
            is CatalogResult.Data -> {
                val park = item.value
                item { CatalogFreshness(item.fallback, busy, onRetry) }
                item { ApfHeading(park.park.name, major = true) }
                if (park.park.location.isNotBlank()) item { Text(park.park.location, color = apfColors.muted) }
                item {
                    ApfPanel {
                        ApfHeading(stringResource(Res.string.discover))
                        park.attractions?.let { Text(stringResource(Res.string.attractions, it)) }
                        park.shows?.let { Text(stringResource(Res.string.shows, it)) }
                        park.restaurants?.let { Text(stringResource(Res.string.restaurants, it)) }
                        park.shops?.let { Text(stringResource(Res.string.shops, it)) }
                        if (listOf(park.attractions, park.shows, park.restaurants, park.shops).all { it == null })
                            ApfStatus(stringResource(Res.string.no_stats))
                    }
                }
                item { Text(stringResource(Res.string.source), style = MaterialTheme.typography.labelMedium, color = apfColors.muted) }
            }
            null -> Unit
            else -> item { ApfStatus(catalogMessage(item), error = true); ApfAction(stringResource(Res.string.retry), !busy, onRetry) }
        }
    }
}
