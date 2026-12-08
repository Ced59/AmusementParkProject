package apf.mobile.application

import apf.mobile.domain.Park
import apf.mobile.domain.ParkPage
import apf.mobile.domain.ParkDetail
import kotlinx.coroutines.test.runTest
import kotlin.test.*

class ResilientCatalogTest {
    @Test fun matchingPageSurvivesTransientFailureButNotExpiryOrOtherQuery() = runTest {
        val upstream = Fixture()
        var now = 0L
        val repo = ResilientCatalogRepository(upstream) { now }
        val fresh = assertIs<CatalogResult.Data<ParkPage>>(repo.parks("a", 1))
        assertNull(fresh.fallback)
        upstream.error = CatalogResult.NetworkError
        val cached = assertIs<CatalogResult.Data<ParkPage>>(repo.parks("a", 1))
        assertEquals(fresh.value, cached.value)
        assertEquals(CatalogResult.NetworkError, cached.fallback)
        assertEquals(CatalogResult.NetworkError, repo.parks("b", 1))
        assertEquals(CatalogResult.NetworkError, repo.parks("a", 2))
        now = 600001
        assertEquals(CatalogResult.NetworkError, repo.parks("a", 1))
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
        val initial = assertIs<CatalogResult.Data<ParkPage>>(repo.parks("a", 1))
        for (restriction in CatalogResult.Restricted.entries) {
            upstream.error = restriction
            val cached = assertIs<CatalogResult.Data<ParkPage>>(repo.parks("a", 1))
            assertEquals(initial.value, cached.value)
            assertEquals(restriction, cached.fallback)
            assertEquals(restriction, repo.parks("b", 1))
        }
        now = 600001
        assertEquals<CatalogResult<*>?>(upstream.error, repo.parks("a", 1))
    }

    private class Fixture : CatalogRepository {
        var error: CatalogResult<Nothing>? = null
        private val park = Park("park", "Test", null, null)
        override suspend fun parks(query: String, page: Int): CatalogResult<ParkPage> =
            error ?: CatalogResult.Data(ParkPage(listOf(park), page, 1))
        override suspend fun detail(id: String): CatalogResult<ParkDetail> =
            error ?: CatalogResult.Data(ParkDetail(park, 1, null, null, null))
    }
}
