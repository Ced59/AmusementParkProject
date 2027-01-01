package apf.mobile.application

import apf.mobile.domain.GeoMath
import apf.mobile.domain.GeoParkPage
import apf.mobile.domain.ParkItem
import apf.mobile.domain.ParkItemPage
import apf.mobile.domain.ParkMapPoint
import apf.mobile.domain.ParkOpeningHours
import apf.mobile.domain.ParkPage
import apf.mobile.domain.ParkDetail
import apf.mobile.domain.ParkPricing
import apf.mobile.domain.SearchPage
import apf.mobile.domain.StandaloneAttraction

sealed interface CatalogResult<out T> {
    data class Data<T>(val value: T, val fallback: CatalogResult<Nothing>? = null) : CatalogResult<T>
    data class HttpError(val status: Int, val validProblemDetails: Boolean = false, val retryAfterSeconds: Long? = null) : CatalogResult<Nothing>
    enum class Restricted : CatalogResult<Nothing> { MAINTENANCE, UPDATE_REQUIRED, CATALOG_DISABLED }
    data object NetworkError : CatalogResult<Nothing>
    data object InvalidResponse : CatalogResult<Nothing>
    data object Unconfigured : CatalogResult<Nothing>
}
interface CatalogRepository {
    suspend fun parks(query: String, filters: ParkFilters, page: Int): CatalogResult<ParkPage>
    suspend fun detail(id: String): CatalogResult<ParkDetail>
    suspend fun search(query: String, category: SearchCategory?, page: Int): CatalogResult<SearchPage>
    suspend fun standalone(id: String): CatalogResult<StandaloneAttraction>
    /** IMP-037 practical park page: published calendar window around today. */
    suspend fun openingHours(parkId: String): CatalogResult<ParkOpeningHours>
    /** IMP-037 practical park page: current published prices. */
    suspend fun pricing(parkId: String): CatalogResult<ParkPricing>
    /** IMP-037: one page of the park's public items. */
    suspend fun parkItems(parkId: String, page: Int): CatalogResult<ParkItemPage>
    /** IMP-037: one public item with its facts and access conditions. */
    suspend fun parkItem(id: String): CatalogResult<ParkItem>
    /** IMP-036 world radar: the minimal points of the visible parks matching an optional term. */
    suspend fun mapPoints(query: String): CatalogResult<List<ParkMapPoint>>
    /** IMP-036 geographic search: one page of the parks around a centre, inside a radius. */
    suspend fun geoSearch(latitude: Double, longitude: Double, radiusKm: Int, page: Int): CatalogResult<GeoParkPage>
}

/** Radius choices of the world radar (IMP-036), in kilometres. */
val RADAR_RADII_KM: List<Int> = listOf(10, 25, 50, 100, 250)
const val DEFAULT_RADAR_RADIUS_KM = 50

class BrowseParks(private val repository: CatalogRepository) {
    suspend fun parks(query: String, filters: ParkFilters = ParkFilters.NONE, page: Int = 1): CatalogResult<ParkPage> =
        repository.parks(query.trim().take(80), filters.normalized(), page.coerceIn(1, 100000))

    /**
     * Global search (IMP-035): a term, a category, or the "everything"
     * mode, which always names the contract's full category set — so an
     * empty term is a legal browse there (parks first, then the matching
     * park items, in the server's kind-priority order) instead of the
     * server's 400 (recipe fix, IMP-037).
     */
    suspend fun globalSearch(query: String, category: SearchCategory?, page: Int = 1): CatalogResult<SearchPage> {
        val term = query.trim().take(80)
        return repository.search(term, category, page.coerceIn(1, 100000))
    }

    suspend fun detail(id: String): CatalogResult<ParkDetail> = repository.detail(id)
    suspend fun standalone(id: String): CatalogResult<StandaloneAttraction> = repository.standalone(id)
    suspend fun openingHours(parkId: String): CatalogResult<ParkOpeningHours> = repository.openingHours(parkId)
    suspend fun pricing(parkId: String): CatalogResult<ParkPricing> = repository.pricing(parkId)
    suspend fun parkItems(parkId: String, page: Int = 1): CatalogResult<ParkItemPage> =
        repository.parkItems(parkId, page.coerceIn(1, 100000))
    suspend fun parkItem(id: String): CatalogResult<ParkItem> = repository.parkItem(id)

    suspend fun mapPoints(query: String): CatalogResult<List<ParkMapPoint>> =
        repository.mapPoints(query.trim().take(80))

    /**
     * Geographic search (IMP-036): the centre is validated here so no
     * out-of-range coordinate ever reaches the wire, and the radius is
     * one of the radar's published choices (the server's own default
     * applies otherwise). An invalid centre is a programming error,
     * never a user-facing state.
     */
    suspend fun geoSearch(
        latitude: Double, longitude: Double, radiusKm: Int, page: Int = 1,
    ): CatalogResult<GeoParkPage> {
        require(GeoMath.isValidPosition(latitude, longitude))
        return repository.geoSearch(
            latitude, longitude,
            radiusKm.takeIf { it in RADAR_RADII_KM } ?: DEFAULT_RADAR_RADIUS_KM,
            page.coerceIn(1, 100000),
        )
    }
}
enum class Environment(val label: String, val baseUrl: String?) {
    DEV("Dev", "https://amusement-parks.fun/api"),
    STAGING("Staging", null),
    PRODUCTION("Production", "https://amusement-parks.fun/api");
    companion object {
        fun fromName(name: String): Environment = when (name) {
            "dev" -> DEV
            "staging" -> STAGING
            "production" -> PRODUCTION
            else -> error("Unknown APF environment")
        }
    }
}
