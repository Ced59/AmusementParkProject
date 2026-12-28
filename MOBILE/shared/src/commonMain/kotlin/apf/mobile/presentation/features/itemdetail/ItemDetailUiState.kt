package apf.mobile.presentation.features.itemdetail

import apf.mobile.application.CatalogResult
import apf.mobile.domain.ParkItem

internal data class ItemDetailUiState(
    val itemId: String,
    val result: CatalogResult<ParkItem>?,
    val busy: Boolean,
)
