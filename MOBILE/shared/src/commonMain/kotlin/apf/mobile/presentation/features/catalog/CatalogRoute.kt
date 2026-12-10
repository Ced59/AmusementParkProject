package apf.mobile.presentation.features.catalog

import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import apf.mobile.application.Environment
import apf.mobile.application.OfflineDownloads
import apf.mobile.presentation.features.explore.ExploreScreen
import apf.mobile.presentation.features.explore.ExploreUiState
import apf.mobile.presentation.features.parkdetail.ParkDetailScreen
import apf.mobile.presentation.features.parkdetail.ParkDetailUiState

@Composable
internal fun CatalogRoute(
    environment: Environment, version: String, explore: ExploreUiState, detail: ParkDetailUiState,
    listState: LazyListState, detailState: LazyListState, onQueryChange: (String) -> Unit,
    load: (String, Int) -> Unit, open: (String) -> Unit, onBack: () -> Unit, onRetry: () -> Unit,
    pilot: OfflineDownloads? = null,
) {
    val selected = detail.parkId.isNotBlank()
    key(selected) {
        if (selected) ParkDetailScreen(environment, version, detail, detailState, onBack, onRetry, pilot)
        else ExploreScreen(environment, version, explore, listState, onQueryChange, load, open, onRetry)
    }
}
