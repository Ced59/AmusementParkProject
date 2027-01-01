package apf.mobile.presentation.features.radar

import apf.mobile.application.BrowseParks
import apf.mobile.application.CatalogRepository
import apf.mobile.application.CatalogResult
import apf.mobile.application.ParkFilters
import apf.mobile.domain.GeoPark
import apf.mobile.domain.GeoParkPage
import apf.mobile.domain.Park
import apf.mobile.domain.ParkDetail
import apf.mobile.domain.ParkItem
import apf.mobile.domain.ParkItemPage
import apf.mobile.domain.ParkMapPoint
import apf.mobile.domain.ParkOpeningHours
import apf.mobile.domain.ParkPage
import apf.mobile.domain.ParkPricing
import apf.mobile.domain.SearchPage
import apf.mobile.domain.StandaloneAttraction
import apf.mobile.application.SearchCategory
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

class RadarStateHolderTest {
    private class Fixture : CatalogRepository {
        var points: List<ParkMapPoint> = emptyList()
        var placePoints: List<ParkMapPoint>? = null
        var geoPages: Map<Int, GeoParkPage> = emptyMap()
        var geoError: CatalogResult<GeoParkPage>? = null
        var pointsCalls = 0
        var pointsQueries = mutableListOf<String>()
        var geoCalls = mutableListOf<Triple<Double, Int, Int>>()

        override suspend fun parks(query: String, filters: ParkFilters, page: Int): CatalogResult<ParkPage> =
            CatalogResult.NetworkError
        override suspend fun detail(id: String): CatalogResult<ParkDetail> = CatalogResult.NetworkError
        override suspend fun search(query: String, category: SearchCategory?, page: Int): CatalogResult<SearchPage> =
            CatalogResult.NetworkError
        override suspend fun standalone(id: String): CatalogResult<StandaloneAttraction> = CatalogResult.NetworkError
        override suspend fun openingHours(parkId: String): CatalogResult<ParkOpeningHours> = CatalogResult.NetworkError
        override suspend fun pricing(parkId: String): CatalogResult<ParkPricing> = CatalogResult.NetworkError
        override suspend fun parkItems(parkId: String, page: Int): CatalogResult<ParkItemPage> = CatalogResult.NetworkError
        override suspend fun parkItem(id: String): CatalogResult<ParkItem> = CatalogResult.NetworkError
        override suspend fun mapPoints(query: String): CatalogResult<List<ParkMapPoint>> {
            pointsCalls++
            pointsQueries += query
            val matches = placePoints
            return CatalogResult.Data(if (query.isNotBlank() && matches != null) matches else points)
        }
        override suspend fun geoSearch(
            latitude: Double, longitude: Double, radiusKm: Int, page: Int,
        ): CatalogResult<GeoParkPage> {
            geoCalls += Triple(latitude, radiusKm, page)
            return geoError ?: CatalogResult.Data(geoPages[page] ?: GeoParkPage(emptyList(), page, 0))
        }
    }

    private fun geo(id: String, distanceKm: Double) = GeoPark(
        Park(id, "Parc $id", null, null), 50.0, 3.0, distanceKm)

    @Test fun resultsAreRankedByDistanceAndPagesMerge() = runTest {
        val repo = Fixture()
        repo.geoPages = mapOf(
            1 to GeoParkPage(listOf(geo("far", 40.0), geo("near", 5.0)), 1, 2),
            2 to GeoParkPage(listOf(geo("mid", 20.0)), 2, 2),
        )
        val holder = RadarStateHolder(BrowseParks(repo), backgroundScope)
        holder.useCenter(RadarCenter(50.0, 3.0, "Lille", RadarCenterSource.PLACE))
        runCurrent()
        assertEquals(listOf("near", "far"), holder.state.results.map { it.park.id })
        assertEquals(1, holder.state.resultsPage)
        holder.loadMore()
        runCurrent()
        assertEquals(listOf("near", "mid", "far"), holder.state.results.map { it.park.id })
        assertEquals(2, holder.state.resultsPage)
        // No third page exists: loadMore is a no-op now.
        holder.loadMore()
        runCurrent()
        assertEquals(2, repo.geoCalls.size)
    }

    @Test fun changingTheRadiusRestartsTheSearch() = runTest {
        val repo = Fixture()
        repo.geoPages = mapOf(1 to GeoParkPage(listOf(geo("a", 3.0)), 1, 1))
        val holder = RadarStateHolder(BrowseParks(repo), backgroundScope)
        holder.useCenter(RadarCenter(50.0, 3.0, "", RadarCenterSource.MAP))
        runCurrent()
        holder.useRadius(250)
        runCurrent()
        assertEquals(listOf(50, 250), repo.geoCalls.map { it.second })
        assertEquals(1, holder.state.resultsPage)
        // Same radius again: no reload.
        holder.useRadius(250)
        runCurrent()
        assertEquals(2, repo.geoCalls.size)
    }

    @Test fun aGeoFailureIsNamedAndKeepsThePoints() = runTest {
        val repo = Fixture()
        repo.points = listOf(ParkMapPoint("p1", "Parc p1", "Lille", "FR", "Operating", null, 50.0, 3.0))
        repo.geoError = CatalogResult.NetworkError
        val holder = RadarStateHolder(BrowseParks(repo), backgroundScope)
        holder.loadPoints()
        runCurrent()
        assertIs<CatalogResult.Data<List<ParkMapPoint>>>(holder.state.points)
        holder.useCenter(RadarCenter(50.0, 3.0, "", RadarCenterSource.POSITION))
        runCurrent()
        assertEquals(CatalogResult.NetworkError, holder.state.resultsError)
        assertTrue(holder.state.results.isEmpty())
        // The points survive the geo failure (R4: no silent blanking).
        assertIs<CatalogResult.Data<List<ParkMapPoint>>>(holder.state.points)
        // And a retry after recovery fills the list.
        repo.geoError = null
        repo.geoPages = mapOf(1 to GeoParkPage(listOf(geo("a", 3.0)), 1, 1))
        holder.retryResults()
        runCurrent()
        assertNull(holder.state.resultsError)
        assertEquals(listOf("a"), holder.state.results.map { it.park.id })
    }

    @Test fun pointsLoadIsReusedUntilForced() = runTest {
        val repo = Fixture()
        val holder = RadarStateHolder(BrowseParks(repo), backgroundScope)
        holder.loadPoints()
        runCurrent()
        holder.loadPoints()
        runCurrent()
        assertEquals(1, repo.pointsCalls)
        holder.retryPoints()
        runCurrent()
        assertEquals(2, repo.pointsCalls)
        // The world set is always requested unfiltered: the query
        // field belongs to the place search, never to the markers.
        assertEquals(listOf("", ""), repo.pointsQueries)
    }

    @Test fun placeSearchKeepsTheWorldPointsUnfiltered() = runTest {
        val repo = Fixture()
        repo.points = listOf(ParkMapPoint("world", "Parc world", "Lille", "FR", "Operating", null, 50.0, 3.0))
        repo.placePoints = listOf(ParkMapPoint("match", "Parc match", "Arras", "FR", "Operating", null, 50.4, 2.8))
        val holder = RadarStateHolder(BrowseParks(repo), backgroundScope)
        holder.loadPoints()
        runCurrent()
        holder.setQuery("match")
        holder.searchPlaces()
        runCurrent()
        assertEquals(listOf("match"),
            (holder.state.placeResults as CatalogResult.Data<List<ParkMapPoint>>).value.map { it.id })
        // The radar markers still hold the whole world set.
        assertEquals(listOf("world"),
            (holder.state.points as CatalogResult.Data<List<ParkMapPoint>>).value.map { it.id })
        assertEquals(listOf("", "match"), repo.pointsQueries)
        // Choosing the suggestion as centre drops the suggestions,
        // never the points.
        holder.useCenter(RadarCenter(50.4, 2.8, "Parc match", RadarCenterSource.PLACE))
        runCurrent()
        assertNull(holder.state.placeResults)
        assertEquals(listOf("world"),
            (holder.state.points as CatalogResult.Data<List<ParkMapPoint>>).value.map { it.id })
    }

    @Test fun paginationFailureKeepsLoadedResultsAndRetryMergesThePage() = runTest {
        val repo = Fixture()
        repo.geoPages = mapOf(
            1 to GeoParkPage(listOf(geo("near", 5.0)), 1, 2),
            2 to GeoParkPage(listOf(geo("far", 40.0)), 2, 2),
        )
        val holder = RadarStateHolder(BrowseParks(repo), backgroundScope)
        holder.useCenter(RadarCenter(50.0, 3.0, "", RadarCenterSource.MAP))
        runCurrent()
        assertEquals(listOf("near"), holder.state.results.map { it.park.id })
        repo.geoError = CatalogResult.NetworkError
        holder.loadMore()
        runCurrent()
        // The loaded page stays available, the failure is named and
        // the page does not advance (Codex review).
        assertEquals(listOf("near"), holder.state.results.map { it.park.id })
        assertEquals(CatalogResult.NetworkError, holder.state.resultsError)
        assertEquals(1, holder.state.resultsPage)
        repo.geoError = null
        holder.retryResults()
        runCurrent()
        assertNull(holder.state.resultsError)
        assertEquals(listOf("near", "far"), holder.state.results.map { it.park.id })
        assertEquals(2, holder.state.resultsPage)
    }

    @Test fun cachedFallbacksArePreservedForDisplay() = runTest {
        // The resilient decorator answers Data(fallback = cause) when a
        // transient failure is served from cache: the radar must keep
        // that freshness information for its notices (Codex review).
        val repo = object : CatalogRepository by Fixture() {
            override suspend fun mapPoints(query: String): CatalogResult<List<ParkMapPoint>> =
                CatalogResult.Data(emptyList(), CatalogResult.NetworkError)
            override suspend fun geoSearch(
                latitude: Double, longitude: Double, radiusKm: Int, page: Int,
            ): CatalogResult<GeoParkPage> =
                CatalogResult.Data(GeoParkPage(listOf(geo("a", 3.0)), page, 1), CatalogResult.NetworkError)
        }
        val holder = RadarStateHolder(BrowseParks(repo), backgroundScope)
        holder.loadPoints()
        runCurrent()
        assertEquals(CatalogResult.NetworkError, holder.state.pointsFallback)
        holder.useCenter(RadarCenter(50.0, 3.0, "", RadarCenterSource.MAP))
        runCurrent()
        assertEquals(CatalogResult.NetworkError, holder.state.resultsFallback)
        assertNull(holder.state.resultsError)
    }

    @Test fun refreshResultsRestartsAtTheFirstPage() = runTest {
        // The cached-results notice refreshes: it must re-request page
        // 1, not the next page (Codex review).
        val repo = Fixture()
        repo.geoPages = mapOf(1 to GeoParkPage(listOf(geo("far", 40.0), geo("near", 5.0)), 1, 1))
        val holder = RadarStateHolder(BrowseParks(repo), backgroundScope)
        holder.useCenter(RadarCenter(50.0, 3.0, "", RadarCenterSource.MAP))
        runCurrent()
        assertEquals(1, repo.geoCalls.last().third)
        assertEquals(listOf("near", "far"), holder.state.results.map { it.park.id })
        // Change what page 1 returns, then refresh: the request must
        // target page 1 again and REPLACE the previous results.
        repo.geoPages = mapOf(1 to GeoParkPage(listOf(geo("fresh", 7.0)), 1, 1))
        holder.refreshResults()
        runCurrent()
        assertEquals(1, repo.geoCalls.last().third)
        assertEquals(listOf("fresh"), holder.state.results.map { it.park.id })
    }

    @Test fun restoreKeepsAnUnpersistedGpsCentre() = runTest {
        val repo = Fixture()
        repo.geoPages = mapOf(1 to GeoParkPage(listOf(geo("a", 3.0)), 1, 1))
        val holder = RadarStateHolder(BrowseParks(repo), backgroundScope)
        holder.useCenter(RadarCenter(50.0, 3.0, "", RadarCenterSource.POSITION))
        runCurrent()
        assertEquals(listOf("a"), holder.state.results.map { it.park.id })
        // Reopening the radar restores from the snapshot, which never
        // persists a GPS centre: the in-memory centre and its results
        // must survive (Codex review).
        holder.restore("", null, 50, RadarMode.MAP)
        runCurrent()
        assertEquals(RadarCenterSource.POSITION, holder.state.center?.source)
        assertEquals(listOf("a"), holder.state.results.map { it.park.id })
        // And a radius change still relaunches against the kept centre.
        holder.useRadius(250)
        runCurrent()
        assertEquals(250, repo.geoCalls.last().second)
    }

    @Test fun mapUnavailableFallsBackToTheList() = runTest {
        val holder = RadarStateHolder(BrowseParks(Fixture()), backgroundScope)
        assertEquals(RadarMode.MAP, holder.state.mode)
        holder.onMapUnavailable()
        assertTrue(holder.state.mapUnavailable)
        assertEquals(RadarMode.LIST, holder.state.mode)
    }
}
