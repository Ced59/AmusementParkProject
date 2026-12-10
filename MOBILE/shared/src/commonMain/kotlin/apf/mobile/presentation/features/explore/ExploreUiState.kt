package apf.mobile.presentation.features.explore

import apf.mobile.application.CatalogResult
import apf.mobile.domain.ParkPage

internal data class ExploreUiState(
    val query: String,
    val submitted: String,
    val result: CatalogResult<ParkPage>?,
    val busy: Boolean,
)
