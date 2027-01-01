package apf.mobile.application

import apf.mobile.domain.Park
import apf.mobile.domain.ParkPage
import apf.mobile.domain.ParkDetail
import apf.mobile.domain.SearchPage
import apf.mobile.domain.StandaloneAttraction
import kotlinx.coroutines.test.runTest
import kotlin.test.*

class ResilientCatalogTest {
    @Test fun matchingPageSurvivesTransientFailureButNotExpiryOrOtherQuery() = runTest {
        val upstream = Fixture()
        var now = 0L
        val repo = ResilientCatalogRepository(upstream) { now }
        val fresh = assertIs<CatalogResult.Data<ParkPage>>(repo.parks("a", ParkFilters.NONE, 1))
        assertNull(fresh.fallback)
        upstream.error = CatalogResult.NetworkError
        val cached = assertIs<CatalogResult.Data<ParkPage>>(repo.parks("a", ParkFilters.NONE, 1))
        assertEquals(fresh.value, cached.value)
        assertEquals(CatalogResult.NetworkError, cached.fallback)
        assertEquals(CatalogResult.NetworkError, repo.parks("b", ParkFilters.NONE, 1))
        assertEquals(CatalogResult.NetworkError, repo.parks("a", ParkFilters.NONE, 2))
        now = 600001
        assertEquals(CatalogResult.NetworkError, repo.parks("a", ParkFilters.NONE, 1))
    }

    @Test fun accessRevokedPurgesMatchingDetailAndCacheIsIsolated() = runTest {
        val upstream = Fixture()
        val repo = ResilientCatalogRepository(upstream) { 0L }
        assertIs<CatalogResult.Data<ParkDetail>>(repo.detail("park"))
        upstream.error = CatalogResult.HttpError(503)
        assertEquals(CatalogResult.HttpError(503), assertIs<CatalogResult.Data<ParkDetail>>(repo.detail("park")).fallback)
        assertEquals(CatalogResult.HttpError(503), ResilientCatalogRepository(upstream).detail("park"))
        upstream.error = CatalogResult.HttpError(404)
        assertEquals(CatalogResult.HttpError(404), repo.detail("park"))
        upstream.error = CatalogResult.NetworkError
        assertEquals(CatalogResult.NetworkError, repo.detail("park"))
    }

    @Test fun explicitOperationalRestrictionsKeepOnlyCompatibleTemporaryReads() = runTest {
        val upstream = Fixture()
        var now = 0L
        val repo = ResilientCatalogRepository(upstream) { now }
        val initial = assertIs<CatalogResult.Data<ParkPage>>(repo.parks("a", ParkFilters.NONE, 1))
        for (restriction in CatalogResult.Restricted.entries) {
            upstream.error = restriction
            val cached = assertIs<CatalogResult.Data<ParkPage>>(repo.parks("a", ParkFilters.NONE, 1))
            assertEquals(initial.value, cached.value)
            assertEquals(restriction, cached.fallback)
            assertEquals(restriction, repo.parks("b", ParkFilters.NONE, 1))
        }
        now = 600001
        assertEquals<CatalogResult<*>?>(upstream.error, repo.parks("a", ParkFilters.NONE, 1))
    }

    @Test fun filtersArePartOfThePageCacheKey() = runTest {
        val upstream = Fixture()
        val repo = ResilientCatalogRepository(upstream) { 0L }
        val zoo = ParkFilters(type = ParkTypeFilter.ZOO)
        assertIs<CatalogResult.Data<ParkPage>>(repo.parks("a", zoo, 1))
        upstream.error = CatalogResult.NetworkError
        val cached = assertIs<CatalogResult.Data<ParkPage>>(repo.parks("a", zoo, 1))
        assertEquals(CatalogResult.NetworkError, cached.fallback)
        // Same query and page but no filter: a different request, no fallback.
        assertEquals(CatalogResult.NetworkError, repo.parks("a", ParkFilters.NONE, 1))
    }

    @Test fun practiceResultsSurviveTransientFailuresPerKey() = runTest {
        val upstream = Fixture()
        val repo = ResilientCatalogRepository(upstream) { 0L }
        assertIs<CatalogResult.Data<apf.mobile.domain.ParkOpeningHours>>(repo.openingHours("park"))
        assertIs<CatalogResult.Data<apf.mobile.domain.ParkPricing>>(repo.pricing("park"))
        assertIs<CatalogResult.Data<apf.mobile.domain.ParkItemPage>>(repo.parkItems("park", 1))
        assertIs<CatalogResult.Data<apf.mobile.domain.ParkItem>>(repo.parkItem("item-1"))
        upstream.error = CatalogResult.NetworkError
        val cachedHours = assertIs<CatalogResult.Data<apf.mobile.domain.ParkOpeningHours>>(repo.openingHours("park"))
        assertEquals(CatalogResult.NetworkError, cachedHours.fallback)
        assertEquals(CatalogResult.NetworkError, repo.openingHours("other"))
        val cachedItems = assertIs<CatalogResult.Data<apf.mobile.domain.ParkItemPage>>(repo.parkItems("park", 1))
        assertEquals(CatalogResult.NetworkError, cachedItems.fallback)
        // Another page of the same park is a different cache key.
        assertEquals(CatalogResult.NetworkError, repo.parkItems("park", 2))
        val cachedItem = assertIs<CatalogResult.Data<apf.mobile.domain.ParkItem>>(repo.parkItem("item-1"))
        assertEquals(CatalogResult.NetworkError, cachedItem.fallback)
        assertEquals(CatalogResult.NetworkError, repo.parkItem("item-2"))
    }

    @Test fun geoResultsSurviveTransientFailuresPerKey() = runTest {
        // IMP-036: the radar's two reads ride the same bounded cache —
        // same key falls back, another centre/radius/query does not.
        val upstream = Fixture()
        val repo = ResilientCatalogRepository(upstream) { 0L }
        assertIs<CatalogResult.Data<List<apf.mobile.domain.ParkMapPoint>>>(repo.mapPoints("Lille"))
        assertIs<CatalogResult.Data<apf.mobile.domain.GeoParkPage>>(repo.geoSearch(50.0, 3.0, 50, 1))
        upstream.error = CatalogResult.NetworkError
        val cachedPoints = assertIs<CatalogResult.Data<List<apf.mobile.domain.ParkMapPoint>>>(repo.mapPoints("Lille"))
        assertEquals(CatalogResult.NetworkError, cachedPoints.fallback)
        assertEquals(CatalogResult.NetworkError, repo.mapPoints("Paris"))
        val cachedGeo = assertIs<CatalogResult.Data<apf.mobile.domain.GeoParkPage>>(repo.geoSearch(50.0, 3.0, 50, 1))
        assertEquals(CatalogResult.NetworkError, cachedGeo.fallback)
        assertEquals(CatalogResult.NetworkError, repo.geoSearch(50.0, 3.0, 100, 1))
        assertEquals(CatalogResult.NetworkError, repo.geoSearch(48.0, 2.0, 50, 1))
    }

    @Test fun searchAndStandaloneSurviveTransientFailures() = runTest {
        val upstream = Fixture()
        val repo = ResilientCatalogRepository(upstream) { 0L }
        assertIs<CatalogResult.Data<SearchPage>>(repo.search("tour", SearchCategory.PARK, 1))
        assertIs<CatalogResult.Data<StandaloneAttraction>>(repo.standalone("lieu-1"))
        upstream.error = CatalogResult.NetworkError
        val cachedSearch = assertIs<CatalogResult.Data<SearchPage>>(repo.search("tour", SearchCategory.PARK, 1))
        assertEquals(CatalogResult.NetworkError, cachedSearch.fallback)
        assertEquals(CatalogResult.NetworkError, repo.search("tour", null, 1))
        val cachedStandalone = assertIs<CatalogResult.Data<StandaloneAttraction>>(repo.standalone("lieu-1"))
        assertEquals(CatalogResult.NetworkError, cachedStandalone.fallback)
        assertEquals(CatalogResult.NetworkError, repo.standalone("lieu-2"))
    }

    private class Fixture : CatalogRepository {
        var error: CatalogResult<Nothing>? = null
        private val park = Park("park", "Test", null, null)
        override suspend fun parks(query: String, filters: ParkFilters, page: Int): CatalogResult<ParkPage> =
            error ?: CatalogResult.Data(ParkPage(listOf(park), page, 1))
        override suspend fun detail(id: String): CatalogResult<ParkDetail> =
            error ?: CatalogResult.Data(ParkDetail(park, 1, null, null, null))
        override suspend fun search(query: String, category: SearchCategory?, page: Int): CatalogResult<SearchPage> =
            error ?: CatalogResult.Data(SearchPage(emptyList(), page, 1))
        override suspend fun standalone(id: String): CatalogResult<StandaloneAttraction> =
            error ?: CatalogResult.Data(StandaloneAttraction(id, "Lieu test", null, null, null, null, null, null))
        override suspend fun openingHours(parkId: String): CatalogResult<apf.mobile.domain.ParkOpeningHours> =
            error ?: CatalogResult.Data(apf.mobile.domain.ParkOpeningHours.empty(parkId))
        override suspend fun pricing(parkId: String): CatalogResult<apf.mobile.domain.ParkPricing> =
            error ?: CatalogResult.Data(apf.mobile.domain.ParkPricing.empty(parkId))
        override suspend fun parkItems(parkId: String, page: Int): CatalogResult<apf.mobile.domain.ParkItemPage> =
            error ?: CatalogResult.Data(apf.mobile.domain.ParkItemPage(emptyList(), page, 1))
        override suspend fun parkItem(id: String): CatalogResult<apf.mobile.domain.ParkItem> =
            error ?: CatalogResult.Data(apf.mobile.domain.ParkItem(id, "park", "Élément test", null, null, null, null, null, null))
        override suspend fun mapPoints(query: String): CatalogResult<List<apf.mobile.domain.ParkMapPoint>> =
            error ?: CatalogResult.Data(emptyList())
        override suspend fun geoSearch(latitude: Double, longitude: Double, radiusKm: Int, page: Int): CatalogResult<apf.mobile.domain.GeoParkPage> =
            error ?: CatalogResult.Data(apf.mobile.domain.GeoParkPage(emptyList(), page, 0))
    }
}
