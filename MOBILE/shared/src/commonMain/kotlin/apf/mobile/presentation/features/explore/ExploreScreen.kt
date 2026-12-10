package apf.mobile.presentation.features.explore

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
internal fun ExploreScreen(
    environment: Environment, version: String, uiState: ExploreUiState,
    listState: LazyListState, onQueryChange: (String) -> Unit, load: (String, Int) -> Unit,
    open: (String) -> Unit, onRetry: () -> Unit,
) {
    val query = uiState.query
    val submitted = uiState.submitted
    val result = uiState.result
    val busy = uiState.busy
    val focus = LocalFocusManager.current
    CatalogFrame(environment, version, listState) {
        item { ApfHeading(stringResource(Res.string.explore)) }
        item { ApfField(query, onQueryChange, stringResource(Res.string.park_name), !busy, modifier = Modifier.testTag("catalog:query")) }
        item {
            ApfAction(if (query.isBlank()) stringResource(Res.string.show_parks) else stringResource(Res.string.search),
                !busy && environment.baseUrl != null, { focus.clearFocus(); load(query, 1) }, modifier = Modifier.fillMaxWidth().testTag("catalog:search"))
        }
        if (environment.baseUrl == null) item { ApfStatus(stringResource(Res.string.staging_missing)) }
        if (busy) item { ApfLoading(stringResource(Res.string.loading)) }
        when (val current = result) {
            is CatalogResult.Data -> {
                val page = current.value
                item { CatalogFreshness(current.fallback, busy, onRetry) }
                if (page.parks.isEmpty()) item { ApfStatus(stringResource(Res.string.no_parks)) }
                else {
                    item { ApfStatusChip(page.totalPages?.let { stringResource(Res.string.page_total, page.page, it) } ?: stringResource(Res.string.page, page.page)) }
                    items(page.parks, key = { "park:" + it.id }) { park ->
                        ApfListEntry(park.name, park.location, !busy, modifier = Modifier.testTag("catalog:park:" + park.id)) { open(park.id) }
                    }
                }
                item {
                    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        ApfAction(stringResource(Res.string.previous), !busy && page.page > 1, { load(submitted, page.page - 1) },
                            primary = false, modifier = Modifier.fillMaxWidth())
                        ApfAction(stringResource(Res.string.next), !busy && page.page < 100000 &&
                            (page.totalPages?.let { page.page < it } ?: (page.parks.size == 20)),
                            { load(submitted, page.page + 1) }, primary = false, modifier = Modifier.fillMaxWidth())
                    }
                }
            }
            null -> if (!busy) item { ApfStatus(stringResource(Res.string.intro)) }
            else -> item { ApfStatus(catalogMessage(current), error = true); ApfAction(stringResource(Res.string.retry), !busy, onRetry) }
        }
    }
}
