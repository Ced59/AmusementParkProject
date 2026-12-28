package apf.mobile.presentation.features.radar

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import apf.mobile.application.BrowseParks
import apf.mobile.application.CatalogResult
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/**
 * State holder of the world radar (IMP-036): owns the world point set,
 * the chosen centre, the radius and the paginated around-a-centre
 * results. Every load is generation-guarded the way the catalog holder
 * guards its own: a late answer for a superseded centre, radius or query
 * is dropped, never merged. The server does not rank geo-search answers,
 * so pages are merged here and ranked by straight-line distance — the
 * list the user reads is always nearest-first.
 */
internal class RadarStateHolder(
    private val browse: BrowseParks,
    private val scope: CoroutineScope,
) {
    var state by mutableStateOf(RadarUiState())
        private set

    private var pointsGeneration = 0
    private var pointsJob: Job? = null
    private var placeGeneration = 0
    private var placeJob: Job? = null
    private var resultsGeneration = 0
    private var resultsJob: Job? = null

    /** Restores the persisted radar state (snapshot) without loading. */
    fun restore(
        query: String, center: RadarCenter?, radiusKm: Int, mode: RadarMode,
    ) {
        // A GPS centre is deliberately never persisted: reopening the
        // radar within the session must not erase the in-memory
        // centre — nor strand its results without a centre — just
        // because the snapshot carries none (Codex review). A
        // persisted centre always wins; a fresh holder (process
        // restore) has no centre to keep.
        val effectiveCenter = center ?: state.center
        state = state.copy(query = query, center = effectiveCenter, radiusKm = radiusKm, mode = mode)
        if (effectiveCenter != null && state.resultsPage == 0 && state.resultsError == null) {
            loadResults(firstPage = true)
        }
    }

    fun setQuery(query: String) {
        // Suggestions belong to the query they answered: typing a new
        // query drops them instead of letting stale matches resurface.
        state = state.copy(query = query.take(80), placeResults = null)
    }

    fun setMode(mode: RadarMode) {
        state = state.copy(mode = mode)
    }

    fun onMapUnavailable() {
        state = state.copy(mapUnavailable = true, mode = RadarMode.LIST)
    }

    /**
     * Loads the UNFILTERED world points — the radar markers. This set
     * is never the place search's: filtering lives in [searchPlaces]
     * so the map always shows every point, whatever the query field
     * contains (Codex review). A completed load is reused (the
     * resilient decorator caches upstream too); a failed load may be
     * retried explicitly.
     */
    fun loadPoints(force: Boolean = false) {
        if (!force && state.points is CatalogResult.Data) return
        if (pointsJob?.isActive == true && !force) return
        val generation = ++pointsGeneration
        pointsJob?.cancel()
        state = state.copy(pointsBusy = true)
        pointsJob = scope.launch {
            val result = browse.mapPoints("")
            if (generation != pointsGeneration) return@launch
            state = state.copy(
                points = result,
                pointsFallback = (result as? CatalogResult.Data)?.fallback,
                pointsBusy = false,
            )
        }
    }

    /**
     * Searches places matching the query field into [RadarUiState.placeResults]
     * ONLY: the world point set (map markers, no-centre list) is left
     * untouched, and choosing one of the suggestions as the centre
     * therefore never loses the unfiltered points (Codex review).
     */
    fun searchPlaces() {
        val query = state.query.trim()
        if (query.isBlank()) return
        val generation = ++placeGeneration
        placeJob?.cancel()
        state = state.copy(placeBusy = true)
        placeJob = scope.launch {
            val result = browse.mapPoints(query)
            if (generation != placeGeneration) return@launch
            state = state.copy(placeResults = result, placeBusy = false)
        }
    }

    fun useCenter(center: RadarCenter) {
        // Choosing a centre ends the place search: its suggestions and
        // any in-flight search are dropped, the world points stay.
        placeGeneration++
        placeJob?.cancel()
        state = state.copy(
            placeResults = null,
            placeBusy = false,
            center = center,
            results = emptyList(),
            resultsPage = 0,
            resultsTotalPages = null,
            resultsError = null,
            resultsFallback = null,
        )
        loadResults(firstPage = true)
    }

    fun useRadius(radiusKm: Int) {
        if (radiusKm == state.radiusKm) return
        state = state.copy(
            radiusKm = radiusKm,
            results = emptyList(),
            resultsPage = 0,
            resultsTotalPages = null,
            resultsError = null,
            resultsFallback = null,
        )
        if (state.center != null) loadResults(firstPage = true)
    }

    fun loadMore() {
        val total = state.resultsTotalPages
        if (state.resultsBusy || state.center == null) return
        if (total != null && state.resultsPage >= total) return
        if (total == null && state.resultsPage > 0) return
        loadResults(firstPage = false)
    }

    fun retryResults() {
        if (state.center == null) return
        loadResults(firstPage = state.resultsPage == 0)
    }

    /** Refresh for the cached-results notice: restart from the first
     * page. Retrying a failed page load (retryResults) and refreshing
     * cached pages are different operations — a "refresh" that fetched
     * the next page would clear the warning without updating anything
     * (Codex review). */
    fun refreshResults() {
        if (state.center == null || state.resultsBusy) return
        loadResults(firstPage = true)
    }

    fun retryPoints() = loadPoints(force = true)

    private fun loadResults(firstPage: Boolean) {
        val center = state.center ?: return
        val radiusKm = state.radiusKm
        val page = if (firstPage) 1 else state.resultsPage + 1
        val generation = ++resultsGeneration
        resultsJob?.cancel()
        state = state.copy(resultsBusy = true, resultsError = if (firstPage) null else state.resultsError)
        resultsJob = scope.launch {
            val result = browse.geoSearch(center.latitude, center.longitude, radiusKm, page)
            if (generation != resultsGeneration) return@launch
            state = when (result) {
                is CatalogResult.Data -> {
                    val merged = if (firstPage) result.value.parks else state.results + result.value.parks
                    state.copy(
                        results = merged.distinctBy { it.park.id }.sortedBy { it.distanceKm },
                        resultsPage = result.value.page,
                        resultsTotalPages = result.value.totalPages,
                        resultsError = null,
                        resultsFallback = result.fallback,
                        resultsBusy = false,
                    )
                }
                else -> state.copy(
                    resultsError = result,
                    resultsFallback = null,
                    resultsBusy = false,
                )
            }
        }
    }
}
