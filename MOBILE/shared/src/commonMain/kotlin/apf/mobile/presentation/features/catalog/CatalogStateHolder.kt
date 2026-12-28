package apf.mobile.presentation.features.catalog

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import apf.mobile.application.BrowseParks
import apf.mobile.application.CatalogResult
import apf.mobile.application.ParkFilters
import apf.mobile.application.SearchCategory
import apf.mobile.domain.ParkDetail
import apf.mobile.domain.ParkItem
import apf.mobile.domain.ParkItemPage
import apf.mobile.domain.ParkOpeningHours
import apf.mobile.domain.ParkPage
import apf.mobile.domain.ParkPricing
import apf.mobile.domain.SearchPage
import apf.mobile.domain.StandaloneAttraction
import apf.mobile.presentation.features.explore.ExploreMode
import apf.mobile.presentation.features.explore.ExploreUiState
import apf.mobile.presentation.features.itemdetail.ItemDetailUiState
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
    // IMP-037: the practical sections of the park page (hours, pricing,
    // items) load alongside the detail, each in its own result so one
    // failed section never hides the others (R4).
    var hours by mutableStateOf<CatalogResult<ParkOpeningHours>?>(null)
        private set
    var pricing by mutableStateOf<CatalogResult<ParkPricing>?>(null)
        private set
    var items by mutableStateOf<CatalogResult<ParkItemPage>?>(null)
        private set
    var itemsHasMore by mutableStateOf(false)
        private set
    var itemsBusy by mutableStateOf(false)
        private set
    var item by mutableStateOf<CatalogResult<ParkItem>?>(null)
        private set
    private var listKey: Triple<String, ParkFilters, Int>? = null
    private var detailKey: String? = null
    private var searchKey: Triple<String, SearchCategory?, Int>? = null
    private var standaloneKey: String? = null
    private var practiceKey: String? = null
    private var itemKey: String? = null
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
        resetPractice()
    }

    fun resetStandalone() {
        standaloneKey = null
        standalone = null
    }

    fun resetPractice() {
        practiceKey = null
        hours = null
        pricing = null
        items = null
        itemsHasMore = false
    }

    fun resetItem() {
        itemKey = null
        item = null
    }

    fun requestReload() { retry++ }

    fun refresh(selected: Boolean) {
        // Refreshing the park also invalidates its practical sections:
        // without this, a failed hours/pricing/items load could never be
        // recovered without leaving and reopening the park (Codex review).
        if (selected) { detailKey = null; resetPractice() } else listKey = null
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

    fun refreshItem() {
        itemKey = null
        requestReload()
    }

    fun exploreState(
        query: String, submitted: String, page: Int, mode: ExploreMode,
        filters: ParkFilters, countryDraft: String, category: SearchCategory?,
    ) = ExploreUiState(query, submitted, mode, filters, countryDraft, category, result, searchResult,
        busy || (page > 0 && (if (mode == ExploreMode.GLOBAL) searchResult == null else result == null)))

    fun detailState(parkId: String) =
        ParkDetailUiState(parkId, detail, busy || (parkId.isNotBlank() && detail == null),
            hours, pricing, items, itemsHasMore, itemsBusy)

    fun standaloneState(standaloneId: String) =
        StandaloneUiState(standaloneId, standalone, busy || (standaloneId.isNotBlank() && standalone == null))

    fun itemState(itemId: String) =
        ItemDetailUiState(itemId, item, busy || (itemId.isNotBlank() && item == null))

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

    /**
     * IMP-037 practical sections for the open park page. Pricing is only
     * requested when the detail summary says a current pricing document
     * exists; each section keeps its own result.
     */
    suspend fun loadPractice(parkId: String, withPricing: Boolean) {
        if (practiceKey == parkId) return
        hours = browse.openingHours(parkId)
        if (withPricing) pricing = browse.pricing(parkId)
        val first = browse.parkItems(parkId, 1)
        items = first
        itemsHasMore = (first as? CatalogResult.Data)?.value?.let { page ->
            page.totalPages?.let { page.page < it } ?: (page.items.size == 20)
        } ?: false
        practiceKey = parkId
    }

    suspend fun loadMoreItems(parkId: String) {
        val current = (items as? CatalogResult.Data)?.value ?: return
        if (!itemsHasMore || itemsBusy) return
        itemsBusy = true
        try {
            when (val next = browse.parkItems(parkId, current.page + 1)) {
                is CatalogResult.Data -> {
                    // The answer belongs to the park page that asked for it:
                    // if the reader moved to another park (or refreshed)
                    // while the request was in flight, the loaded page no
                    // longer matches and the stale answer is dropped.
                    if (practiceKey != parkId ||
                        (items as? CatalogResult.Data)?.value !== current) return
                    items = CatalogResult.Data(
                        ParkItemPage(current.items + next.value.items, next.value.page, next.value.totalPages),
                        (items as? CatalogResult.Data)?.fallback)
                    itemsHasMore = next.value.totalPages?.let { next.value.page < it }
                        ?: (next.value.items.size == 20)
                }
                // A failed extra page keeps the loaded items on screen;
                // the section-level retry stays available through refresh.
                else -> Unit
            }
        } finally { itemsBusy = false }
    }

    suspend fun loadItem(id: String, onLoaded: () -> Unit) {
        if (itemKey == id) return
        item = null
        busy = true
        try {
            item = browse.parkItem(id)
            itemKey = id
            onLoaded()
        } finally { busy = false }
    }
}
