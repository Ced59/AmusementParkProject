package apf.mobile.presentation.features.catalog

import apf.mobile.application.BrowseParks
import apf.mobile.application.CatalogRepository
import apf.mobile.application.CatalogResult
import apf.mobile.application.ParkFilters
import apf.mobile.application.ParkTypeFilter
import apf.mobile.application.SearchCategory
import apf.mobile.domain.Park
import apf.mobile.domain.ParkDetail
import apf.mobile.domain.ParkPage
import apf.mobile.domain.SearchPage
import apf.mobile.domain.StandaloneAttraction
import apf.mobile.presentation.features.explore.ExploreMode
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.*

class CatalogStateHolderTest {
    private fun CatalogStateHolder.explore(query: String, submitted: String, page: Int) =
        exploreState(query, submitted, page, ExploreMode.PARKS, ParkFilters.NONE, "", null)

    @Test fun listAndDetailReuseOnlyCompletedMatchingRequestsAndRefresh() = runTest {
        val repo = TestRepository()
        val holder = CatalogStateHolder(BrowseParks(repo))
        var loaded = 0
        assertFalse(holder.explore("", "", 0).busy)
        assertTrue(holder.explore("", "", 1).busy)
        holder.loadList("Europa", ParkFilters.NONE, 1) { loaded++ }
        holder.loadList("Europa", ParkFilters.NONE, 1) { loaded++ }
        assertEquals(1, repo.searches)
        assertEquals(1, loaded)
        assertFalse(holder.explore("Europa", "Europa", 1).busy)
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
        holder.loadList("Europa", ParkFilters.NONE, 1) { loaded++ }
        assertEquals(2, repo.searches)
        holder.refresh(false)
        holder.loadList("Europa", ParkFilters.NONE, 1) { loaded++ }
        assertEquals(3, repo.searches)
        assertEquals(2, holder.retry)
    }

    @Test fun changedFiltersReloadTheList() = runTest {
        val repo = TestRepository()
        val holder = CatalogStateHolder(BrowseParks(repo))
        holder.loadList("Europa", ParkFilters.NONE, 1) {}
        holder.loadList("Europa", ParkFilters(type = ParkTypeFilter.ZOO), 1) {}
        assertEquals(2, repo.searches)
        holder.loadList("Europa", ParkFilters(type = ParkTypeFilter.ZOO), 1) {}
        assertEquals(2, repo.searches)
    }

    @Test fun globalSearchAndStandaloneReuseCompletedRequests() = runTest {
        val repo = TestRepository()
        val holder = CatalogStateHolder(BrowseParks(repo))
        holder.loadSearch("tour", null, 1) {}
        holder.loadSearch("tour", null, 1) {}
        assertEquals(1, repo.globalSearches)
        holder.loadSearch("tour", SearchCategory.PARK, 1) {}
        assertEquals(2, repo.globalSearches)
        assertNotNull(holder.searchResult)
        holder.loadStandalone("lieu-1") {}
        holder.loadStandalone("lieu-1") {}
        assertEquals(1, repo.standalones)
        assertNotNull(holder.standaloneState("lieu-1").result)
        holder.refreshStandalone()
        holder.loadStandalone("lieu-1") {}
        assertEquals(2, repo.standalones)
        holder.resetSearch()
        assertNull(holder.searchResult)
        assertNull(holder.standalone)
    }

    @Test fun globalSearchWithoutTermOrCategoryIsRefusedLocally() = runTest {
        val repo = TestRepository()
        val holder = CatalogStateHolder(BrowseParks(repo))
        holder.loadSearch("  ", null, 1) {}
        assertEquals(0, repo.globalSearches)
        assertEquals(CatalogResult.InvalidResponse, holder.searchResult)
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test fun cancelledRequestDoesNotBecomeACompletedCacheEntry() = runTest {
        val repo = TestRepository().apply { suspendSearch = true }
        val holder = CatalogStateHolder(BrowseParks(repo))
        val job = launch { holder.loadList("Europa", ParkFilters.NONE, 1) { fail("Cancelled request completed") } }
        runCurrent()
        assertEquals(1, repo.searches)
        job.cancelAndJoin()
        assertNull(holder.result)
        repo.suspendSearch = false
        holder.loadList("Europa", ParkFilters.NONE, 1) {}
        assertEquals(2, repo.searches)
        assertFalse(holder.explore("Europa", "Europa", 1).busy)
    }

    private class TestRepository : CatalogRepository {
        var searches = 0
        var details = 0
        var globalSearches = 0
        var standalones = 0
        var suspendSearch = false
        private val park = Park("park-1", "Europa-Park", null, "DE")
        override suspend fun parks(query: String, filters: ParkFilters, page: Int): CatalogResult<ParkPage> {
            searches++
            if (suspendSearch) awaitCancellation()
            return CatalogResult.Data(ParkPage(listOf(park), page, 1))
        }
        override suspend fun detail(id: String): CatalogResult<ParkDetail> {
            details++
            return CatalogResult.Data(ParkDetail(park, 1, 0, 0, 0))
        }
        override suspend fun search(query: String, category: SearchCategory?, page: Int): CatalogResult<SearchPage> {
            globalSearches++
            return CatalogResult.Data(SearchPage(emptyList(), page, 1))
        }
        override suspend fun standalone(id: String): CatalogResult<StandaloneAttraction> {
            standalones++
            return CatalogResult.Data(StandaloneAttraction(id, "Lieu test", null, null, null, null, null, null))
        }
    }
}
