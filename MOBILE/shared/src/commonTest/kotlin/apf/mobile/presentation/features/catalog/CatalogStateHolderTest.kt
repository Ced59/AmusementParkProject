package apf.mobile.presentation.features.catalog

import apf.mobile.application.BrowseParks
import apf.mobile.application.CatalogRepository
import apf.mobile.application.CatalogResult
import apf.mobile.domain.Park
import apf.mobile.domain.ParkDetail
import apf.mobile.domain.ParkPage
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.*

class CatalogStateHolderTest {
    @Test fun listAndDetailReuseOnlyCompletedMatchingRequestsAndRefresh() = runTest {
        val repo = TestRepository()
        val holder = CatalogStateHolder(BrowseParks(repo))
        var loaded = 0
        assertFalse(holder.exploreState("", "", 0).busy)
        assertTrue(holder.exploreState("", "", 1).busy)
        holder.loadList("Europa", 1) { loaded++ }
        holder.loadList("Europa", 1) { loaded++ }
        assertEquals(1, repo.searches)
        assertEquals(1, loaded)
        assertFalse(holder.exploreState("Europa", "Europa", 1).busy)
        holder.loadDetail("park-1") { loaded++ }
        holder.loadDetail("park-1") { loaded++ }
        assertEquals(1, repo.details)
        assertNotNull(holder.detailState("park-1").detail)
        holder.refresh(true)
        holder.loadDetail("park-1") { loaded++ }
        assertEquals(2, repo.details)
        assertEquals(1, holder.retry)
        holder.resetSearch()
        assertNull(holder.result)
        assertNull(holder.detail)
        holder.loadList("Europa", 1) { loaded++ }
        assertEquals(2, repo.searches)
        holder.refresh(false)
        holder.loadList("Europa", 1) { loaded++ }
        assertEquals(3, repo.searches)
        assertEquals(2, holder.retry)
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test fun cancelledRequestDoesNotBecomeACompletedCacheEntry() = runTest {
        val repo = TestRepository().apply { suspendSearch = true }
        val holder = CatalogStateHolder(BrowseParks(repo))
        val job = launch { holder.loadList("Europa", 1) { fail("Cancelled request completed") } }
        runCurrent()
        assertEquals(1, repo.searches)
        job.cancelAndJoin()
        assertNull(holder.result)
        repo.suspendSearch = false
        holder.loadList("Europa", 1) {}
        assertEquals(2, repo.searches)
        assertFalse(holder.exploreState("Europa", "Europa", 1).busy)
    }

    private class TestRepository : CatalogRepository {
        var searches = 0
        var details = 0
        var suspendSearch = false
        private val park = Park("park-1", "Europa-Park", null, "DE")
        override suspend fun parks(query: String, page: Int): CatalogResult<ParkPage> {
            searches++
            if (suspendSearch) awaitCancellation()
            return CatalogResult.Data(ParkPage(listOf(park), page, 1))
        }
        override suspend fun detail(id: String): CatalogResult<ParkDetail> {
            details++
            return CatalogResult.Data(ParkDetail(park, 1, 0, 0, 0))
        }
    }
}
