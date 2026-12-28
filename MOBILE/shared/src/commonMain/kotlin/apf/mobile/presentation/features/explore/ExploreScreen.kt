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
import apf.mobile.application.ParkFilters
import apf.mobile.application.SearchCategory
import apf.mobile.presentation.designsystem.components.*
import apf.mobile.presentation.features.catalog.components.*
import apf.mobile.presentation.features.explore.components.ExploreFilters
import apf.mobile.presentation.features.explore.components.SearchHitRow
import apf.mobile.resources.*
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun ExploreScreen(
    environment: Environment, version: String, uiState: ExploreUiState,
    listState: LazyListState, onQueryChange: (String) -> Unit,
    load: (String, Int) -> Unit, loadSearch: (String, Int) -> Unit,
    onModeChange: (ExploreMode) -> Unit,
    onFiltersChange: (ParkFilters) -> Unit, onFiltersReset: () -> Unit, onCountryChange: (String) -> Unit,
    onCategoryChange: (SearchCategory?) -> Unit,
    open: (String) -> Unit, openStandalone: (String) -> Unit, openItem: (String) -> Unit,
    onRetry: () -> Unit,
    onOpenRadar: () -> Unit = {},
) {
    val query = uiState.query
    val submitted = uiState.submitted
    val busy = uiState.busy
    val global = uiState.mode == ExploreMode.GLOBAL
    val focus = LocalFocusManager.current
    CatalogFrame(environment, version, listState) {
        item { ApfHeading(stringResource(Res.string.explore)) }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ApfChoiceChip(stringResource(Res.string.mode_parks), !global, !busy,
                    Modifier.testTag("catalog:mode:parks")) { onModeChange(ExploreMode.PARKS) }
                ApfChoiceChip(stringResource(Res.string.mode_global), global, !busy,
                    Modifier.testTag("catalog:mode:global")) { onModeChange(ExploreMode.GLOBAL) }
            }
        }
        item {
            ApfField(query, onQueryChange,
                stringResource(if (global) Res.string.search_global_label else Res.string.park_name),
                !busy, modifier = Modifier.testTag("catalog:query"))
        }
        item {
            // Every mode can be submitted empty: the parks list browses,
            // a category browses its kind, and the "everything" mode
            // browses the full category set (recipe fix, IMP-037).
            val canSubmit = !busy && environment.baseUrl != null
            ApfAction(
                when {
                    global && query.isBlank() -> stringResource(Res.string.browse_all)
                    !global && query.isBlank() -> stringResource(Res.string.show_parks)
                    else -> stringResource(Res.string.search)
                },
                canSubmit,
                { focus.clearFocus(); if (global) loadSearch(query, 1) else load(query, 1) },
                modifier = Modifier.fillMaxWidth().testTag("catalog:search"))
        }
        item {
            // IMP-036: the world radar is its own screen — geographic
            // search around a place, the map or your position.
            ApfAction(stringResource(Res.string.radar_entry), !busy && environment.baseUrl != null,
                onOpenRadar, primary = false,
                modifier = Modifier.fillMaxWidth().testTag("catalog:open-radar"))
        }
        if (environment.baseUrl == null) item { ApfStatus(stringResource(Res.string.staging_missing)) }
        if (global) {
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ApfChoiceChip(stringResource(Res.string.category_all), uiState.category == null, !busy,
                        Modifier.testTag("catalog:category:all")) { onCategoryChange(null) }
                    ApfChoiceChip(stringResource(Res.string.mode_parks), uiState.category == SearchCategory.PARK, !busy,
                        Modifier.testTag("catalog:category:park")) { onCategoryChange(SearchCategory.PARK) }
                    ApfChoiceChip(stringResource(Res.string.category_standalone), uiState.category == SearchCategory.STANDALONE, !busy,
                        Modifier.testTag("catalog:category:standalone")) { onCategoryChange(SearchCategory.STANDALONE) }
                }
            }
        } else {
            item {
                ExploreFilters(uiState.filters, uiState.countryDraft, !busy, onFiltersChange, onFiltersReset, onCountryChange)
            }
        }
        if (busy) item { ApfLoading(stringResource(Res.string.loading)) }
        if (global) {
            when (val current = uiState.searchResult) {
                is CatalogResult.Data -> {
                    val page = current.value
                    item { CatalogFreshness(current.fallback, busy, onRetry) }
                    if (page.hits.isEmpty()) item { ApfStatus(stringResource(Res.string.no_results)) }
                    else {
                        item { ApfStatusChip(page.totalPages?.let { stringResource(Res.string.page_total, page.page, it) } ?: stringResource(Res.string.page, page.page)) }
                        itemsIndexed(page.hits, key = { _, hit -> "hit:" + hit.kind + ":" + hit.id }) { _, hit ->
                            SearchHitRow(hit, !busy, Modifier.testTag("catalog:hit:" + hit.id), open, openStandalone, openItem)
                        }
                    }
                    item {
                        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            ApfAction(stringResource(Res.string.previous), !busy && page.page > 1,
                                { loadSearch(submitted, page.page - 1) }, primary = false, modifier = Modifier.fillMaxWidth())
                            ApfAction(stringResource(Res.string.next), !busy && page.page < 100000 &&
                                (page.totalPages?.let { page.page < it } ?: (page.hits.size == 20)),
                                { loadSearch(submitted, page.page + 1) }, primary = false, modifier = Modifier.fillMaxWidth())
                        }
                    }
                }
                null -> if (!busy) item { ApfStatus(stringResource(Res.string.intro)) }
                else -> item { ApfStatus(catalogMessage(current), error = true); ApfAction(stringResource(Res.string.retry), !busy, onRetry) }
            }
        } else {
            when (val current = uiState.result) {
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
}
