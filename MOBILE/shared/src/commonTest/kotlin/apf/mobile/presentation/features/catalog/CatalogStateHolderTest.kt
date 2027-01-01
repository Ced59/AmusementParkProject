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

    @Test fun globalSearchWithoutTermBrowsesEverything() = runTest {
        // The "everything" mode names the full category set, so an empty
        // term is a legal browse (parks first, then items), not a local
        // refusal (recipe fix, IMP-037).
        val repo = TestRepository()
        val holder = CatalogStateHolder(BrowseParks(repo))
        holder.loadSearch("  ", null, 1) {}
        assertEquals(1, repo.globalSearches)
        assertIs<CatalogResult.Data<SearchPage>>(holder.searchResult)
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

    @Test fun practiceLoadsOncePricingFollowsTheFlagAndItemsAccumulate() = runTest {
        val repo = TestRepository()
        val holder = CatalogStateHolder(BrowseParks(repo))
        holder.loadPractice("park-1", withPricing = false)
        holder.loadPractice("park-1", withPricing = false)
        assertEquals(1, repo.hoursCalls)
        assertEquals(0, repo.pricingCalls)
        assertEquals(1, repo.itemsCalls)
        assertNotNull(holder.detailState("park-1").hours)
        assertNull(holder.detailState("park-1").pricing)
        assertTrue(holder.itemsHasMore)
        holder.loadMoreItems("park-1")
        assertEquals(2, repo.itemsCalls)
        val items = assertIs<CatalogResult.Data<apf.mobile.domain.ParkItemPage>>(holder.items).value
        assertEquals(listOf("item-1", "item-2"), items.items.map { it.id })
        assertFalse(holder.itemsHasMore)
        holder.loadItem("item-1") {}
        holder.loadItem("item-1") {}
        assertEquals(1, repo.itemCalls)
        assertNotNull(holder.itemState("item-1").result)
        // Leaving the park page drops the practice sections with the detail.
        holder.resetDetail()
        assertNull(holder.hours)
        assertNull(holder.items)
    }

    @Test fun practiceLoadsPricingWhenTheDetailAdvertisesIt() = runTest {
        val repo = TestRepository()
        val holder = CatalogStateHolder(BrowseParks(repo))
        holder.loadPractice("park-1", withPricing = true)
        assertEquals(1, repo.pricingCalls)
        assertNotNull(holder.detailState("park-1").pricing)
    }

    @Test fun refreshReloadsThePracticalSections() = runTest {
        val repo = TestRepository()
        val holder = CatalogStateHolder(BrowseParks(repo))
        holder.loadDetail("park-1") {}
        holder.loadPractice("park-1", withPricing = false)
        assertEquals(1, repo.hoursCalls)
        // Refreshing the park invalidates the practice cache too: a failed
        // or stale section can be recovered without reopening the park.
        holder.refresh(true)
        holder.loadDetail("park-1") {}
        holder.loadPractice("park-1", withPricing = false)
        assertEquals(2, repo.hoursCalls)
    }

    @Test fun stalePaginationAnswerNeverReplacesAnotherPark() = runTest {
        val repo = TestRepository()
        val holder = CatalogStateHolder(BrowseParks(repo))
        holder.loadPractice("park-1", withPricing = false)
        assertEquals(listOf("item-1"),
            (holder.items as? CatalogResult.Data)?.value?.items?.map { it.id })
        // While page 2 of park-1 is in flight, the reader opens park-2.
        repo.onSecondPage = { holder.loadPractice("park-2", withPricing = false) }
        holder.loadMoreItems("park-1")
        // The visible items are still park-2's first page: the late park-1
        // answer was dropped instead of appended under the wrong park.
        val visible = (holder.items as? CatalogResult.Data)?.value
        assertEquals(listOf("item-1"), visible?.items?.map { it.id })
        assertEquals(1, visible?.page)
    }

    private class TestRepository : CatalogRepository {
        var searches = 0
        var details = 0
        var globalSearches = 0
        var standalones = 0
        var hoursCalls = 0
        var pricingCalls = 0
        var itemsCalls = 0
        var itemCalls = 0
        var suspendSearch = false
        var onSecondPage: (suspend () -> Unit)? = null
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
        override suspend fun openingHours(parkId: String): CatalogResult<apf.mobile.domain.ParkOpeningHours> {
            hoursCalls++
            return CatalogResult.Data(apf.mobile.domain.ParkOpeningHours.empty(parkId))
        }
        override suspend fun pricing(parkId: String): CatalogResult<apf.mobile.domain.ParkPricing> {
            pricingCalls++
            return CatalogResult.Data(apf.mobile.domain.ParkPricing.empty(parkId))
        }
        override suspend fun parkItems(parkId: String, page: Int): CatalogResult<apf.mobile.domain.ParkItemPage> {
            itemsCalls++
            if (page == 2) onSecondPage?.invoke()
            val summary = apf.mobile.domain.ParkItemSummary("item-$page", "Élément $page", "Attraction", "RollerCoaster", null)
            return CatalogResult.Data(apf.mobile.domain.ParkItemPage(listOf(summary), page, 2))
        }
        override suspend fun parkItem(id: String): CatalogResult<apf.mobile.domain.ParkItem> {
            itemCalls++
            return CatalogResult.Data(apf.mobile.domain.ParkItem(id, "park-1", "Élément test", null, null, null, null, null, null))
        }
        override suspend fun mapPoints(query: String): CatalogResult<List<apf.mobile.domain.ParkMapPoint>> =
            CatalogResult.NetworkError
        override suspend fun geoSearch(
            latitude: Double, longitude: Double, radiusKm: Int, page: Int,
        ): CatalogResult<apf.mobile.domain.GeoParkPage> = CatalogResult.NetworkError
    }
}
