package apf.mobile.presentation.features.parkdetail

import apf.mobile.application.CatalogResult
import apf.mobile.domain.ParkDetail
import apf.mobile.domain.ParkItemPage
import apf.mobile.domain.ParkOpeningHours
import apf.mobile.domain.ParkPricing

internal data class ParkDetailUiState(
    val parkId: String,
    val detail: CatalogResult<ParkDetail>?,
    val busy: Boolean,
    // IMP-037 practical sections; each carries its own result so a failed
    // or empty section never hides the others (R4).
    val hours: CatalogResult<ParkOpeningHours>? = null,
    val pricing: CatalogResult<ParkPricing>? = null,
    val items: CatalogResult<ParkItemPage>? = null,
    val itemsHasMore: Boolean = false,
    val itemsBusy: Boolean = false,
)
