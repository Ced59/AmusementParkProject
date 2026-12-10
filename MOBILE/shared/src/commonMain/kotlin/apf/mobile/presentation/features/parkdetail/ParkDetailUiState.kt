package apf.mobile.presentation.features.parkdetail

import apf.mobile.application.CatalogResult
import apf.mobile.domain.ParkDetail

internal data class ParkDetailUiState(
    val parkId: String,
    val detail: CatalogResult<ParkDetail>?,
    val busy: Boolean,
)
