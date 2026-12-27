package apf.mobile.presentation.features.explore

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import apf.mobile.application.CatalogResult
import apf.mobile.application.Environment
import apf.mobile.presentation.designsystem.components.*
import apf.mobile.presentation.features.catalog.components.*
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
                    itemsIndexed(page.parks, key = { _, park -> "park:" + park.id }) { index, park ->
                        ParkCard(park.name, park.location, index, !busy, modifier = Modifier.testTag("catalog:park:" + park.id)) { open(park.id) }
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
