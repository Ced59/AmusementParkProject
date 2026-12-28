package apf.mobile.presentation.features.explore

import apf.mobile.application.CatalogResult
import apf.mobile.application.ParkFilters
import apf.mobile.application.SearchCategory
import apf.mobile.domain.ParkPage
import apf.mobile.domain.SearchPage

internal enum class ExploreMode { PARKS, GLOBAL }

internal data class ExploreUiState(
    val query: String,
    val submitted: String,
    val mode: ExploreMode,
    val filters: ParkFilters,
    /** Raw country-code field content (0–2 letters); filters applies it at two letters. */
    val countryDraft: String,
    val category: SearchCategory?,
    val result: CatalogResult<ParkPage>?,
    val searchResult: CatalogResult<SearchPage>?,
    val busy: Boolean,
)
