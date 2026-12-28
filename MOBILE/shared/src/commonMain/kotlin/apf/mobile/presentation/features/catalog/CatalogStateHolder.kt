package apf.mobile.presentation.features.catalog

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import apf.mobile.application.BrowseParks
import apf.mobile.application.CatalogResult
import apf.mobile.application.ParkFilters
import apf.mobile.application.SearchCategory
import apf.mobile.domain.ParkDetail
import apf.mobile.domain.ParkPage
import apf.mobile.domain.SearchPage
import apf.mobile.domain.StandaloneAttraction
import apf.mobile.presentation.features.explore.ExploreMode
import apf.mobile.presentation.features.explore.ExploreUiState
import apf.mobile.presentation.features.parkdetail.ParkDetailUiState
import apf.mobile.presentation.features.standalone.StandaloneUiState

/** One bounded explorer session, retained across destinations; the shell owns its cancellable effects. */
internal class CatalogStateHolder(private val browse: BrowseParks) {
    var result by mutableStateOf<CatalogResult<ParkPage>?>(null)
        private set
    var detail by mutableStateOf<CatalogResult<ParkDetail>?>(null)
        private set
    var searchResult by mutableStateOf<CatalogResult<SearchPage>?>(null)
        private set
    var standalone by mutableStateOf<CatalogResult<StandaloneAttraction>?>(null)
        private set
    private var listKey: Triple<String, ParkFilters, Int>? = null
    private var detailKey: String? = null
    private var searchKey: Triple<String, SearchCategory?, Int>? = null
    private var standaloneKey: String? = null
    private var busy by mutableStateOf(false)
    var retry by mutableStateOf(0)
        private set

    fun resetSearch() {
        listKey = null
        result = null
        searchKey = null
        searchResult = null
        resetDetail()
        resetStandalone()
    }

    fun resetDetail() {
        detailKey = null
        detail = null
    }

    fun resetStandalone() {
        standaloneKey = null
        standalone = null
    }

    fun requestReload() { retry++ }

    fun refresh(selected: Boolean) {
        if (selected) detailKey = null else listKey = null
        requestReload()
    }

    fun refreshSearch() {
        searchKey = null
        requestReload()
    }

    fun refreshStandalone() {
        standaloneKey = null
        requestReload()
    }

    fun exploreState(
        query: String, submitted: String, page: Int, mode: ExploreMode,
        filters: ParkFilters, countryDraft: String, category: SearchCategory?,
    ) = ExploreUiState(query, submitted, mode, filters, countryDraft, category, result, searchResult,
        busy || (page > 0 && (if (mode == ExploreMode.GLOBAL) searchResult == null else result == null)))

    fun detailState(parkId: String) =
        ParkDetailUiState(parkId, detail, busy || (parkId.isNotBlank() && detail == null))

    fun standaloneState(standaloneId: String) =
        StandaloneUiState(standaloneId, standalone, busy || (standaloneId.isNotBlank() && standalone == null))

    suspend fun loadList(query: String, filters: ParkFilters, page: Int, onLoaded: () -> Unit) {
        val request = Triple(query, filters, page)
        if (listKey == request) return
        result = null
        busy = true
        try {
            result = browse.parks(query, filters, page)
            listKey = request
            onLoaded()
        } finally { busy = false }
    }

    suspend fun loadSearch(query: String, category: SearchCategory?, page: Int, onLoaded: () -> Unit) {
        val request = Triple(query, category, page)
        if (searchKey == request) return
        searchResult = null
        busy = true
        try {
            searchResult = browse.globalSearch(query, category, page)
            searchKey = request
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

    suspend fun loadStandalone(id: String, onLoaded: () -> Unit) {
        if (standaloneKey == id) return
        standalone = null
        busy = true
        try {
            standalone = browse.standalone(id)
            standaloneKey = id
            onLoaded()
        } finally { busy = false }
    }
}
