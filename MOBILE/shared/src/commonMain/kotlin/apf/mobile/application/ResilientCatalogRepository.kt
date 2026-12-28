package apf.mobile.application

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
import kotlin.time.TimeSource
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * One validated page and one detail per app graph, in memory only. Never reuse
 * data across queries, environments, or explicit access/visibility failures.
 * No automatic retries, no disk persistence, no implication of a downloaded pack.
 */
internal class ResilientCatalogRepository(
    private val upstream: CatalogRepository,
    private val nowMillis: () -> Long = run {
        val origin = TimeSource.Monotonic.markNow()
        val clock: () -> Long = { origin.elapsedNow().inWholeMilliseconds }
        clock
    },
) : CatalogRepository {
    private data class Entry<K, V>(val key: K, val value: V, val savedAt: Long)
    private val mutex = Mutex()
    private var pageEntry: Entry<Triple<String, ParkFilters, Int>, ParkPage>? = null
    private var detailEntry: Entry<String, ParkDetail>? = null
    private var searchEntry: Entry<Triple<String, SearchCategory?, Int>, SearchPage>? = null
    private var standaloneEntry: Entry<String, StandaloneAttraction>? = null
    private var hoursEntry: Entry<String, ParkOpeningHours>? = null
    private var pricingEntry: Entry<String, ParkPricing>? = null
    private var itemsEntry: Entry<Pair<String, Int>, ParkItemPage>? = null
    private var itemEntry: Entry<String, ParkItem>? = null
    private var mapPointsEntry: Entry<String, List<ParkMapPoint>>? = null
    private var geoEntry: Entry<GeoKey, GeoParkPage>? = null

    private data class GeoKey(val latitude: Double, val longitude: Double, val radiusKm: Int, val page: Int)

    override suspend fun parks(query: String, filters: ParkFilters, page: Int): CatalogResult<ParkPage> =
        cached(Triple(query, filters, page), { pageEntry }, { pageEntry = it }) { upstream.parks(query, filters, page) }

    override suspend fun detail(id: String): CatalogResult<ParkDetail> =
        cached(id, { detailEntry }, { detailEntry = it }) { upstream.detail(id) }

    override suspend fun search(query: String, category: SearchCategory?, page: Int): CatalogResult<SearchPage> =
        cached(Triple(query, category, page), { searchEntry }, { searchEntry = it }) { upstream.search(query, category, page) }

    override suspend fun standalone(id: String): CatalogResult<StandaloneAttraction> =
        cached(id, { standaloneEntry }, { standaloneEntry = it }) { upstream.standalone(id) }

    override suspend fun openingHours(parkId: String): CatalogResult<ParkOpeningHours> =
        cached(parkId, { hoursEntry }, { hoursEntry = it }) { upstream.openingHours(parkId) }

    override suspend fun pricing(parkId: String): CatalogResult<ParkPricing> =
        cached(parkId, { pricingEntry }, { pricingEntry = it }) { upstream.pricing(parkId) }

    override suspend fun parkItems(parkId: String, page: Int): CatalogResult<ParkItemPage> =
        cached(parkId to page, { itemsEntry }, { itemsEntry = it }) { upstream.parkItems(parkId, page) }

    override suspend fun parkItem(id: String): CatalogResult<ParkItem> =
        cached(id, { itemEntry }, { itemEntry = it }) { upstream.parkItem(id) }

    override suspend fun mapPoints(query: String): CatalogResult<List<ParkMapPoint>> =
        cached(query, { mapPointsEntry }, { mapPointsEntry = it }) { upstream.mapPoints(query) }

    override suspend fun geoSearch(
        latitude: Double, longitude: Double, radiusKm: Int, page: Int,
    ): CatalogResult<GeoParkPage> =
        cached(GeoKey(latitude, longitude, radiusKm, page), { geoEntry }, { geoEntry = it }) {
            upstream.geoSearch(latitude, longitude, radiusKm, page)
        }

    private suspend fun <K, V> cached(
        key: K,
        read: () -> Entry<K, V>?,
        write: (Entry<K, V>?) -> Unit,
        call: suspend () -> CatalogResult<V>,
    ): CatalogResult<V> {
        val result = call()
        return mutex.withLock {
            when {
                result is CatalogResult.Data -> {
                    write(Entry(key, result.value, nowMillis()))
                    result
                }
                transient(result) -> read()?.takeIf { it.key == key && valid(it.savedAt) }
                    ?.let { CatalogResult.Data(it.value, failure(result)) } ?: result
                else -> { if (read()?.key == key) write(null); result }
            }
        }
    }

    private fun valid(savedAt: Long): Boolean = nowMillis() - savedAt in 0..600_000L
    private fun transient(result: CatalogResult<*>): Boolean =
        result is CatalogResult.Restricted || result == CatalogResult.NetworkError ||
            (result is CatalogResult.HttpError && result.status in setOf(429, 500, 502, 503, 504))
    private fun failure(result: CatalogResult<*>): CatalogResult<Nothing> = when (result) {
        is CatalogResult.Restricted -> result
        is CatalogResult.HttpError -> result
        else -> CatalogResult.NetworkError
    }
}
