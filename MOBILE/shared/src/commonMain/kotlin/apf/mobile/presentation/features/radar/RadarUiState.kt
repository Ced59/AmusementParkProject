package apf.mobile.presentation.features.radar

import apf.mobile.application.CatalogResult
import apf.mobile.domain.GeoPark
import apf.mobile.domain.ParkMapPoint

internal enum class RadarMode { MAP, LIST }

/** Where the radar centre came from — the label shown to the user and
 * the framing behavior differ, never the search itself. */
internal enum class RadarCenterSource { PLACE, MAP, POSITION }

internal data class RadarCenter(
    val latitude: Double,
    val longitude: Double,
    val label: String,
    val source: RadarCenterSource,
)

/**
 * Immutable UI state of the world radar (IMP-036). The world point set
 * and the around-a-centre results are separate loads with separate
 * failures: a failed geo-search never hides the map points, and a failed
 * point load never hides a result list already on screen (R4).
 */
internal data class RadarUiState(
    val query: String = "",
    val points: CatalogResult<List<ParkMapPoint>>? = null,
    /** Set when the points on screen come from the bounded cache
     * (CatalogResult.Data.fallback): the screen says so, with a retry. */
    val pointsFallback: CatalogResult<Nothing>? = null,
    val pointsBusy: Boolean = false,
    /** Place-search suggestions for the query field: a SEPARATE load
     * from the world point set. A place search never replaces the
     * radar markers — choosing a centre keeps every world point on
     * the map (Codex review). */
    val placeResults: CatalogResult<List<ParkMapPoint>>? = null,
    val placeBusy: Boolean = false,
    val center: RadarCenter? = null,
    val radiusKm: Int = 50,
    val results: List<GeoPark> = emptyList(),
    val resultsPage: Int = 0,
    val resultsTotalPages: Int? = null,
    val resultsError: CatalogResult<*>? = null,
    /** Same freshness contract as the points: cached results are
     * labelled, never presented as a current answer. */
    val resultsFallback: CatalogResult<Nothing>? = null,
    val resultsBusy: Boolean = false,
    val mode: RadarMode = RadarMode.MAP,
    /** The map surface reported itself unusable: the list is the radar. */
    val mapUnavailable: Boolean = false,
)
