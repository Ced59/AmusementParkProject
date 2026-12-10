package apf.mobile.presentation.features.catalog

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import apf.mobile.application.BrowseParks
import apf.mobile.application.CatalogResult
import apf.mobile.domain.ParkDetail
import apf.mobile.domain.ParkPage
import apf.mobile.presentation.features.explore.ExploreUiState
import apf.mobile.presentation.features.parkdetail.ParkDetailUiState

/** One bounded explorer session, retained across destinations; the shell owns its cancellable effects. */
internal class CatalogStateHolder(private val browse: BrowseParks) {
    var result by mutableStateOf<CatalogResult<ParkPage>?>(null)
        private set
    var detail by mutableStateOf<CatalogResult<ParkDetail>?>(null)
        private set
    private var listKey: Pair<String, Int>? = null
    private var detailKey: String? = null
    private var busy by mutableStateOf(false)
    var retry by mutableStateOf(0)
        private set

    fun resetSearch() {
        listKey = null
        result = null
        resetDetail()
    }

    fun resetDetail() {
        detailKey = null
        detail = null
    }

    fun requestReload() { retry++ }

    fun refresh(selected: Boolean) {
        if (selected) detailKey = null else listKey = null
        requestReload()
    }

    fun exploreState(query: String, submitted: String, page: Int) =
        ExploreUiState(query, submitted, result, busy || (page > 0 && result == null))

    fun detailState(parkId: String) =
        ParkDetailUiState(parkId, detail, busy || (parkId.isNotBlank() && detail == null))

    suspend fun loadList(query: String, page: Int, onLoaded: () -> Unit) {
        val request = query to page
        if (listKey == request) return
        result = null
        busy = true
        try {
            result = browse.search(query, page)
            listKey = request
            onLoaded()
        } finally { busy = false }
    }

    suspend fun loadDetail(id: String, onLoaded: () -> Unit) {
        if (detailKey == id) return
        detail = null
        busy = true
        try {
            detail = browse.detail(id)
            detailKey = id
            onLoaded()
        } finally { busy = false }
    }
}
