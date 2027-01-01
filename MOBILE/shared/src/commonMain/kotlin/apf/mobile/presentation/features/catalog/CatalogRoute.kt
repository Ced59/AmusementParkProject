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
import apf.mobile.domain.ParkMapPoint
import apf.mobile.presentation.features.downloads.PilotLocationStateHolder
import apf.mobile.presentation.features.itemdetail.ItemDetailScreen
import apf.mobile.presentation.features.itemdetail.ItemDetailUiState
import apf.mobile.presentation.features.parkdetail.ParkDetailScreen
import apf.mobile.presentation.features.parkdetail.ParkDetailUiState
import apf.mobile.presentation.features.radar.RadarCenter
import apf.mobile.presentation.features.radar.RadarMode
import apf.mobile.presentation.features.radar.RadarScreen
import apf.mobile.presentation.features.radar.RadarUiState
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
    // IMP-036 world radar: its own selection below the detail pages, so
    // a park opened from the radar returns to the radar on back.
    radarOpen: Boolean = false,
    radar: RadarUiState = RadarUiState(),
    radarListState: LazyListState = listState,
    radarLocationHolder: PilotLocationStateHolder,
    onOpenRadar: () -> Unit = {},
    onRadarQueryChange: (String) -> Unit = {},
    onRadarPlaceSearch: () -> Unit = {},
    onRadarPickPlace: (ParkMapPoint) -> Unit = {},
    onRadarCenterChosen: (RadarCenter) -> Unit = {},
    onRadarOpenPark: (String) -> Unit = open,
    onRadarRadiusChange: (Int) -> Unit = {},
    onRadarModeChange: (RadarMode) -> Unit = {},
    onRadarLoadMore: () -> Unit = {},
    onRadarRetryResults: () -> Unit = {},
    onRadarRefreshResults: () -> Unit = {},
    onRadarRetryPoints: () -> Unit = {},
    onRadarMapUnavailable: () -> Unit = {},
) {
    val selection = when {
        item.itemId.isNotBlank() -> "item"
        standalone.standaloneId.isNotBlank() -> "standalone"
        detail.parkId.isNotBlank() -> "detail"
        radarOpen -> "radar"
        else -> "explore"
    }
    key(selection) {
        when (selection) {
            "item" -> ItemDetailScreen(environment, version, item, itemState, onBack, onRetry, open)
            "standalone" -> StandaloneScreen(environment, version, standalone, detailState, onBack, onRetry, onOpenWebUrl)
            "detail" -> ParkDetailScreen(environment, version, detail, detailState, onBack, onRetry, pilot,
                onOpenItem = openItem, onShowMoreItems = onShowMoreItems)
            "radar" -> RadarScreen(environment, version, radar, radarListState,
                radarLocationHolder,
                onRadarQueryChange, onRadarPlaceSearch, onRadarPickPlace, onRadarCenterChosen,
                onRadarRadiusChange, onRadarModeChange, onRadarOpenPark, onRadarLoadMore,
                onRadarRetryResults, onRadarRefreshResults, onRadarRetryPoints, onRadarMapUnavailable, onBack)
            else -> ExploreScreen(environment, version, explore, listState, onQueryChange, load, loadSearch,
                onModeChange, onFiltersChange, onFiltersReset, onCountryChange, onCategoryChange,
                open, openStandalone, openItem, onRetry, onOpenRadar)
        }
    }
}
