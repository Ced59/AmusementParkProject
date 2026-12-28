package apf.mobile.presentation.features.catalog

import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import apf.mobile.application.Environment
import apf.mobile.application.OfflineDownloads
import apf.mobile.application.ParkFilters
import apf.mobile.application.SearchCategory
import apf.mobile.presentation.features.explore.ExploreMode
import apf.mobile.presentation.features.explore.ExploreScreen
import apf.mobile.presentation.features.explore.ExploreUiState
import apf.mobile.presentation.features.itemdetail.ItemDetailScreen
import apf.mobile.presentation.features.itemdetail.ItemDetailUiState
import apf.mobile.presentation.features.parkdetail.ParkDetailScreen
import apf.mobile.presentation.features.parkdetail.ParkDetailUiState
import apf.mobile.presentation.features.standalone.StandaloneScreen
import apf.mobile.presentation.features.standalone.StandaloneUiState

@Composable
internal fun CatalogRoute(
    environment: Environment, version: String, explore: ExploreUiState, detail: ParkDetailUiState,
    standalone: StandaloneUiState, item: ItemDetailUiState,
    listState: LazyListState, detailState: LazyListState, itemState: LazyListState, onQueryChange: (String) -> Unit,
    load: (String, Int) -> Unit, loadSearch: (String, Int) -> Unit,
    onModeChange: (ExploreMode) -> Unit,
    onFiltersChange: (ParkFilters) -> Unit, onFiltersReset: () -> Unit, onCountryChange: (String) -> Unit,
    onCategoryChange: (SearchCategory?) -> Unit,
    open: (String) -> Unit, openStandalone: (String) -> Unit, openItem: (String) -> Unit,
    onShowMoreItems: () -> Unit,
    onBack: () -> Unit, onRetry: () -> Unit,
    pilot: OfflineDownloads? = null,
    onOpenWebUrl: ((String) -> Unit)? = null,
) {
    val selection = when {
        item.itemId.isNotBlank() -> "item"
        standalone.standaloneId.isNotBlank() -> "standalone"
        detail.parkId.isNotBlank() -> "detail"
        else -> "explore"
    }
    key(selection) {
        when (selection) {
            "item" -> ItemDetailScreen(environment, version, item, itemState, onBack, onRetry, open)
            "standalone" -> StandaloneScreen(environment, version, standalone, detailState, onBack, onRetry, onOpenWebUrl)
            "detail" -> ParkDetailScreen(environment, version, detail, detailState, onBack, onRetry, pilot,
                onOpenItem = openItem, onShowMoreItems = onShowMoreItems)
            else -> ExploreScreen(environment, version, explore, listState, onQueryChange, load, loadSearch,
                onModeChange, onFiltersChange, onFiltersReset, onCountryChange, onCategoryChange,
                open, openStandalone, openItem, onRetry)
        }
    }
}
