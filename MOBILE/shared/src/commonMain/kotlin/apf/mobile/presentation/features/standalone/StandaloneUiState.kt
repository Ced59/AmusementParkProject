package apf.mobile.presentation.features.standalone

import apf.mobile.application.CatalogResult
import apf.mobile.domain.StandaloneAttraction

internal data class StandaloneUiState(
    val standaloneId: String,
    val result: CatalogResult<StandaloneAttraction>?,
    val busy: Boolean,
)
