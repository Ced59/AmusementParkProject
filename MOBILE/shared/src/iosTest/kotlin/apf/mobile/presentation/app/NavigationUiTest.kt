package apf.mobile.presentation.app

import apf.mobile.presentation.navigation.*
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.*
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import apf.mobile.application.OfflineDownloads
import apf.mobile.application.OfflineDownloadOffer
import apf.mobile.application.OfflineInstalledCopy
import apf.mobile.application.OfflineParkSummary
import apf.mobile.application.OfflineDownloadProgress
import apf.mobile.application.LocalPreferences
import apf.mobile.application.BrowseParks
import apf.mobile.application.ParkFilters
import apf.mobile.application.SearchCategory
import apf.mobile.application.CatalogRepository
import apf.mobile.application.CatalogResult
import apf.mobile.application.Environment
import apf.mobile.application.LocalDiagnostics
import apf.mobile.application.PackRecipeProbe
import apf.mobile.application.PackRecipeAction
import apf.mobile.application.PackRecipeResult
import apf.mobile.application.PackRecipeOutcome
import apf.mobile.application.ManagementRecipeRequest
import apf.mobile.application.ManagementRecipeResult
import apf.mobile.application.ManagementRecipeAction
import apf.mobile.application.ManagementRecipeNetwork
import apf.mobile.domain.Park
import apf.mobile.domain.ParkPage
import apf.mobile.domain.ParkDetail
import apf.mobile.domain.SearchPage
import apf.mobile.domain.StandaloneAttraction
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.CompletableDeferred
import kotlin.test.Test
import kotlin.test.assertEquals

@OptIn(ExperimentalTestApi::class)
class NavigationUiTest {
    @Test fun shellAndAppearanceSurviveRecreationWithoutNetwork() = runComposeUiTest {
        val preferences = TestPreferences()
        var visible by mutableStateOf(true)
        setContent {
            val density = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(density.density, 2f)) {
                Box(Modifier.width(320.dp).height(568.dp)) {
                    if (visible) ApfApp("staging", "0.1.3", preferences)
                }
            }
        }
        onNodeWithTag("destination:HOME").assertIsSelected()
        onNodeWithTag("destination:EXPLORE").assertIsDisplayed().assertHeightIsAtLeast(48.dp).performClick()
        onNodeWithTag("destination:EXPLORE").assertIsSelected()
        onNodeWithTag("destination:ME").assertIsDisplayed().assertHeightIsAtLeast(48.dp).performClick()
        onNodeWithTag("appearance:DARK").performScrollTo().performClick().assertIsSelected()
        runOnIdle { assertEquals("DARK", preferences.appearance); visible = false }
        waitForIdle()
        runOnIdle { visible = true }
        onNodeWithTag("destination:ME").assertIsSelected()
        onNodeWithTag("appearance:DARK").performScrollTo().assertIsSelected()
        onNodeWithTag("appearance:LIGHT").performScrollTo().performClick().assertIsSelected()
        onNodeWithTag("destination:HOME").performClick().assertIsSelected()
        runOnIdle {
            assertEquals("LIGHT", preferences.appearance)
            assertEquals(1, preferences.generations)
        }
    }
    @Test fun explorerRestoresSearchAndDetailAndCancelsDetachedRequest() = runComposeUiTest {
        val preferences = TestPreferences()
        val repository = TestCatalog()
        val browse = BrowseParks(repository)
        var visible by mutableStateOf(true)
        setContent {
            if (visible) ApfShell(Environment.DEV, "0.1.3", preferences, browse)
        }
        onNodeWithTag("destination:EXPLORE").performClick()
        onNodeWithTag("catalog:query").performTextInput("Europa")
        onNodeWithTag("catalog:search").performClick()
        waitUntil(timeoutMillis = 5000) { repository.searches == 1 }
        // First request intentionally suspends; leaving Explorer cancels it.
        onNodeWithTag("destination:ME").performClick()
        waitUntil(timeoutMillis = 5000) { repository.cancelled == 1 }
        onNodeWithTag("destination:EXPLORE").performClick()
        waitUntil(timeoutMillis = 5000) { repository.searches == 2 }
        onNodeWithTag("catalog").performScrollToNode(hasTestTag("catalog:park:park-1"))
        onNodeWithTag("catalog:park:park-1").performClick()
        waitUntil(timeoutMillis = 5000) { repository.details == 1 }
        runOnIdle { visible = false }
        waitForIdle()
        runOnIdle { visible = true }
        waitUntil(timeoutMillis = 5000) { repository.details == 2 }
        onNodeWithTag("catalog").performScrollToNode(hasTestTag("catalog:back"))
        onNodeWithTag("catalog:back").performClick()
        waitUntil(timeoutMillis = 5000) { repository.searches == 3 }
        onNodeWithTag("catalog").performScrollToNode(hasTestTag("catalog:query"))
        onNodeWithTag("catalog:query").assertTextContains("Europa")
        runOnIdle { assertEquals("Europa", NavigationSnapshot.decode(preferences.navigation).submitted) }
    }

    @Test fun diagnosticsRequireDevAndExplicitActivation() = runComposeUiTest {
        val preferences = TestPreferences()
        val diagnostics = LocalDiagnostics()
        val browse = BrowseParks(TestCatalog())
        var environment by mutableStateOf(Environment.DEV)
        setContent {
            ApfShell(environment, "0.1.5", preferences, browse, diagnostics = diagnostics)
        }
        onNodeWithTag("destination:ME").performClick()
        onNodeWithTag("dev:diagnostics").assertExists()
        onNodeWithTag("dev:diagnostics:json").assertDoesNotExist()
        onNodeWithTag("dev:diagnostics:enable").performScrollTo().performClick()
        onNodeWithTag("dev:diagnostics:json").performScrollTo().performClick()
        onNodeWithTag("dev:diagnostics:report").assertTextContains("reportVersion", substring = true)
        onNodeWithTag("dev:diagnostics:enable").performScrollTo().performClick()
        onNodeWithTag("dev:diagnostics:report").assertDoesNotExist()
        runOnIdle { environment = Environment.PRODUCTION }
        onNodeWithTag("dev:diagnostics").assertDoesNotExist()
        runOnIdle { environment = Environment.STAGING }
        onNodeWithTag("dev:diagnostics").assertDoesNotExist()
    }

    @Test fun offlineRecipeIsExplicitAndDevOnlyAtLargeFont() = runComposeUiTest {
        val preferences = TestPreferences()
        val browse = BrowseParks(TestCatalog())
        var environment by mutableStateOf(Environment.DEV)
        var calls = 0
        val probe = PackRecipeProbe { action ->
            calls++
            assertEquals(PackRecipeAction.CREATE, action)
            PackRecipeResult(PackRecipeOutcome.CREATED, "Fixture park", listOf("Fixture ride"))
        }
        setContent {
            val density = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(density.density, 2f)) {
                Box(Modifier.width(320.dp).height(568.dp)) {
                    ApfShell(environment, "0.2.0", preferences, browse, packRecipeProbe = probe)
                }
            }
        }
        onNodeWithTag("destination:ME").performClick()
        onNodeWithTag("dev:pack-recipe").assertExists()
        runOnIdle { assertEquals(0, calls) }
        onNodeWithTag("dev:pack-recipe:create").performScrollTo().assertHeightIsAtLeast(48.dp).performClick()
        waitUntil(timeoutMillis = 5000) { calls == 1 }
        onNodeWithText("Fixture ride").performScrollTo().assertIsDisplayed()
        runOnIdle { environment = Environment.PRODUCTION }
        onNodeWithTag("dev:pack-recipe").assertDoesNotExist()
        runOnIdle { environment = Environment.STAGING }
        onNodeWithTag("dev:pack-recipe").assertDoesNotExist()
    }
    @Test fun managementRequiresExplicitConfirmationAndReportsOfflineWithoutWaiting() = runComposeUiTest {
        val preferences = TestPreferences()
        val browse = BrowseParks(TestCatalog())
        val calls = mutableListOf<ManagementRecipeRequest>()
        var environment by mutableStateOf(Environment.DEV)
        val probe = object : PackRecipeProbe {
            override suspend fun run(action: PackRecipeAction) = PackRecipeResult(PackRecipeOutcome.FAILED)
            override suspend fun manage(request: ManagementRecipeRequest): ManagementRecipeResult {
                calls += request
                return ManagementRecipeResult(
                    choiceCode = if (request.network == ManagementRecipeNetwork.OFFLINE) "OFFLINE" else "READY",
                    freshnessCode = "OFFLINE_COPY",
                    confirmation = if (request.action == ManagementRecipeAction.PREVIEW_REMOVAL) "fixture-confirm" else null,
                    removalCode = when (request.action) {
                        ManagementRecipeAction.CANCEL_REMOVAL -> "CANCELLED"
                        ManagementRecipeAction.CONFIRM_REMOVAL -> "REMOVED"
                        ManagementRecipeAction.PREVIEW_REMOVAL -> "CONFIRMATION_REQUIRED"
                        else -> null
                    },
                    activeRevision = if (request.action == ManagementRecipeAction.CONFIRM_REMOVAL) null else 1,
                    highWater = 1,
                )
            }
        }
        setContent {
            val density = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(density.density, 2f)) {
                Box(Modifier.width(320.dp).height(568.dp)) {
                    ApfShell(environment, "0.2.3", preferences, browse, packRecipeProbe = probe)
                }
            }
        }
        onNodeWithTag("destination:ME").performClick()
        onNodeWithTag("dev:management-recipe").assertExists()
        onNodeWithTag("dev:management:confirm").assertDoesNotExist()
        onNodeWithTag("dev:management:network").performScrollTo().assertHeightIsAtLeast(48.dp).performClick()
        onNodeWithTag("dev:management:network").performScrollTo().performClick()
        runOnIdle { assertEquals(0, calls.size) }
        onNodeWithTag("dev:management:inspect").performScrollTo().performClick()
        waitUntil(timeoutMillis = 5000) { calls.size == 1 }
        runOnIdle { assertEquals(ManagementRecipeNetwork.OFFLINE, calls.last().network) }
        onNodeWithTag("dev:management:preview").performScrollTo().performClick()
        onNodeWithTag("dev:management:cancel").performScrollTo().performClick()
        waitUntil(timeoutMillis = 5000) { calls.size == 3 }
        onNodeWithTag("dev:management:confirm").assertDoesNotExist()
        onNodeWithTag("dev:management:preview").performScrollTo().performClick()
        onNodeWithTag("dev:management:confirm").performScrollTo().assertHeightIsAtLeast(48.dp).performClick()
        waitUntil(timeoutMillis = 5000) { calls.size == 5 }
        runOnIdle {
            assertEquals(ManagementRecipeAction.CONFIRM_REMOVAL, calls.last().action)
            assertEquals("fixture-confirm", calls.last().confirmation)
            environment = Environment.PRODUCTION
        }
        onNodeWithTag("dev:management-recipe").assertDoesNotExist()
    }
    @Test fun productPilotIsDevOnlyAndNeedsExplicitConsentForTransferAndRemoval() = runComposeUiTest {
        val preferences = TestPreferences()
        var environment by mutableStateOf(Environment.DEV)
        var inspections = 0
        var downloads = 0
        var cancelledDownloads = 0
        val finishTransfer = CompletableDeferred<Unit>()
        var reads = 0
        var opens = 0
        var removals = 0
        var rejectOpen = false
        var installed: OfflineInstalledCopy? = null
        val preview = OfflineDownloadOffer("fr", 2048L, 9L * 1024 * 1024, "2026-12-31T00:00:00Z", listOf("APF"))
        val park = Park("pilot-park", "Pilot park", "France", "FR")
        val browse = BrowseParks(object : CatalogRepository {
            override suspend fun parks(query: String, filters: ParkFilters, page: Int) = CatalogResult.Data(ParkPage(listOf(park), page, 1))
            override suspend fun detail(id: String) = CatalogResult.Data(ParkDetail(park, 1, null, null, null))
            override suspend fun search(query: String, category: SearchCategory?, page: Int) =
                CatalogResult.Data(SearchPage(emptyList(), page, 1))
            override suspend fun standalone(id: String) =
                CatalogResult.Data(StandaloneAttraction(id, "Lieu test", null, null, null, null, null, null))
            override suspend fun openingHours(parkId: String) =
                CatalogResult.Data(apf.mobile.domain.ParkOpeningHours.empty(parkId))
            override suspend fun pricing(parkId: String) =
                CatalogResult.Data(apf.mobile.domain.ParkPricing.empty(parkId))
            override suspend fun parkItems(parkId: String, page: Int) =
                CatalogResult.Data(apf.mobile.domain.ParkItemPage(emptyList(), page, 1))
            override suspend fun parkItem(id: String) =
                CatalogResult.Data(apf.mobile.domain.ParkItem(id, park.id, "Élément test", null, null, null, null, null, null))
            override suspend fun mapPoints(query: String): CatalogResult<List<apf.mobile.domain.ParkMapPoint>> =
                CatalogResult.NetworkError
            override suspend fun geoSearch(
                latitude: Double, longitude: Double, radiusKm: Int, page: Int,
            ): CatalogResult<apf.mobile.domain.GeoParkPage> = CatalogResult.NetworkError
        })
        val port = object : OfflineDownloads {
            override val parkId = park.id
            override val parkName = park.name
            override suspend fun inspect(): CatalogResult<OfflineDownloadOffer?> {
                inspections++
                return CatalogResult.Data(preview)
            }
            override suspend fun download(offer: OfflineDownloadOffer, allowMetered: Boolean,
                                          progress: (OfflineDownloadProgress) -> Unit): CatalogResult<Unit> {
                check(offer === preview && !allowMetered)
                downloads++
                progress(OfflineDownloadProgress.Transferring(512, 1024))
                try { finishTransfer.await() } finally { if (!finishTransfer.isCompleted) cancelledDownloads++ }
                installed = OfflineInstalledCopy("fr", preview.expiresAtUtc, true)
                return CatalogResult.Data(Unit)
            }
            override suspend fun installed(): CatalogResult<OfflineInstalledCopy?> {
                reads++
                return CatalogResult.Data(installed)
            }
            override suspend fun openInstalled(confirmed: OfflineInstalledCopy): CatalogResult<OfflineParkSummary> {
                check(confirmed === installed && confirmed.usable && !confirmed.cleanupPending)
                opens++
                return if (rejectOpen) CatalogResult.InvalidResponse else
                    CatalogResult.Data(OfflineParkSummary(parkId, "Verified local park", "fr", preview.expiresAtUtc, 3, 12))
            }
            override suspend fun remove(confirmed: OfflineInstalledCopy): CatalogResult<Boolean> {
                check(confirmed === installed)
                removals++
                val retry = confirmed.cleanupPending
                installed = if (retry) null else OfflineInstalledCopy("fr", "", false, cleanupPending = true)
                return CatalogResult.Data(!retry)
            }
        }
        setContent {
            Box(Modifier.width(320.dp).height(568.dp)) {
                ApfShell(environment, "0.2.3", preferences, browse, offlineDownloads = port)
            }
        }
        onNodeWithTag("destination:EXPLORE").performClick()
        onNodeWithTag("catalog:search").performClick()
        onNodeWithTag("catalog").performScrollToNode(hasTestTag("catalog:park:pilot-park"))
        onNodeWithTag("catalog:park:pilot-park").performClick()
        onNodeWithTag("catalog").performScrollToNode(hasTestTag("pilot:check"))
        runOnIdle { assertEquals(0, inspections); assertEquals(0, downloads) }
        onNodeWithTag("pilot:check").performClick()
        waitUntil(timeoutMillis = 5000) { inspections == 1 }
        onNodeWithTag("catalog").performScrollToNode(hasTestTag("pilot:confirm"))
        runOnIdle { assertEquals(0, downloads) }
        onNodeWithTag("pilot:confirm").performClick()
        waitUntil(timeoutMillis = 5000) { downloads == 1 }
        onNodeWithTag("catalog").performScrollToNode(hasTestTag("catalog:back"))
        waitForIdle()
        runOnIdle { assertEquals(0, cancelledDownloads); assertEquals(1, downloads) }
        onNodeWithTag("catalog").performScrollToNode(hasTestTag("pilot:pause"))
        onNodeWithTag("pilot:pause").assertExists()
        runOnIdle { assertEquals(0, cancelledDownloads); finishTransfer.complete(Unit) }
        waitUntil(timeoutMillis = 5000) { installed != null }
        onNodeWithTag("destination:ME").performClick()
        runOnIdle { assertEquals(0, reads); assertEquals(0, removals) }
        onNodeWithTag("pilot:refresh").performScrollTo().performClick()
        waitUntil(timeoutMillis = 5000) { reads == 1 }
        runOnIdle { assertEquals(0, opens) }
        onNodeWithTag("pilot:open").performScrollTo().performClick()
        waitUntil(timeoutMillis = 5000) { opens == 1 }
        onNodeWithTag("pilot:local-summary").performScrollTo().assertIsDisplayed()
        onNodeWithText("Verified local park").assertExists()
        onNodeWithTag("pilot:open").assertDoesNotExist()
        onNodeWithTag("pilot:refresh").performScrollTo().performClick()
        waitUntil(timeoutMillis = 5000) { reads == 2 }
        onNodeWithTag("pilot:local-summary").assertDoesNotExist()
        runOnIdle { rejectOpen = true }
        onNodeWithTag("pilot:open").performScrollTo().performClick()
        waitUntil(timeoutMillis = 5000) { opens == 2 }
        onNodeWithTag("pilot:local-summary").assertDoesNotExist()
        onNodeWithTag("pilot:refresh").performScrollTo().performClick()
        waitUntil(timeoutMillis = 5000) { reads == 3 }
        onNodeWithTag("pilot:remove").performScrollTo().performClick()
        runOnIdle { assertEquals(0, removals) }
        onNodeWithTag("pilot:confirm-remove").performScrollTo().performClick()
        waitUntil(timeoutMillis = 5000) { removals == 1 && reads == 4 }
        onNodeWithTag("pilot:open").assertDoesNotExist()
        onNodeWithTag("pilot:remove").performScrollTo().performClick()
        runOnIdle { assertEquals(1, removals) }
        onNodeWithTag("pilot:confirm-remove").performScrollTo().performClick()
        waitUntil(timeoutMillis = 5000) { removals == 2 }
        runOnIdle { environment = Environment.PRODUCTION }
        onNodeWithTag("pilot:installed").assertDoesNotExist()
        runOnIdle { environment = Environment.STAGING }
        onNodeWithTag("pilot:installed").assertDoesNotExist()
    }

}

private class TestPreferences : LocalPreferences {
    var appearance: String? = null
    var navigation: String? = null
    var identity: String? = null
    var generations = 0
    var dismissed = false
    override fun readAppearance() = appearance
    override fun writeAppearance(value: String) { appearance = value }
    override fun readNavigation() = navigation
    override fun writeNavigation(value: String) { navigation = value }
    override fun readAnonymousId() = identity
    override fun writeAnonymousId(value: String) { identity = value }
    override fun newAnonymousId(): String { generations++; return "12345678-1234-4234-8234-123456789abc" }
    override fun onboardingDismissed() = dismissed
    override fun dismissOnboarding() { dismissed = true }
}

private class TestCatalog : CatalogRepository {
    var searches = 0
    var cancelled = 0
    var details = 0
    private val park = Park("park-1", "Europa Park fixture", "Rust", "DE")
    override suspend fun parks(query: String, filters: ParkFilters, page: Int): CatalogResult<ParkPage> {
        searches++
        if (searches == 1) {
            try { awaitCancellation() } finally { cancelled++ }
        }
        return CatalogResult.Data(ParkPage(listOf(park), page, 1))
    }
    override suspend fun detail(id: String): CatalogResult<ParkDetail> {
        details++
        return CatalogResult.Data(ParkDetail(park, 1, 2, 3, 4))
    }
    override suspend fun search(query: String, category: SearchCategory?, page: Int): CatalogResult<SearchPage> =
        CatalogResult.Data(SearchPage(emptyList(), page, 1))
    override suspend fun standalone(id: String): CatalogResult<StandaloneAttraction> =
        CatalogResult.Data(StandaloneAttraction(id, "Lieu test", null, null, null, null, null, null))
    override suspend fun openingHours(parkId: String): CatalogResult<apf.mobile.domain.ParkOpeningHours> =
        CatalogResult.Data(apf.mobile.domain.ParkOpeningHours.empty(parkId))
    override suspend fun pricing(parkId: String): CatalogResult<apf.mobile.domain.ParkPricing> =
        CatalogResult.Data(apf.mobile.domain.ParkPricing.empty(parkId))
    override suspend fun parkItems(parkId: String, page: Int): CatalogResult<apf.mobile.domain.ParkItemPage> =
        CatalogResult.Data(apf.mobile.domain.ParkItemPage(emptyList(), page, 1))
    override suspend fun parkItem(id: String): CatalogResult<apf.mobile.domain.ParkItem> =
        CatalogResult.Data(apf.mobile.domain.ParkItem(id, "park-1", "Élément test", null, null, null, null, null, null))
    override suspend fun mapPoints(query: String): CatalogResult<List<apf.mobile.domain.ParkMapPoint>> =
        CatalogResult.NetworkError
    override suspend fun geoSearch(
        latitude: Double, longitude: Double, radiusKm: Int, page: Int,
    ): CatalogResult<apf.mobile.domain.GeoParkPage> = CatalogResult.NetworkError
}
