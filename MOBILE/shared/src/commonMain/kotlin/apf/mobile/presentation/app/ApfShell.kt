package apf.mobile.presentation.app

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import apf.mobile.application.Appearance
import apf.mobile.application.BrowseParks
import apf.mobile.application.CatalogResult
import apf.mobile.application.Environment
import apf.mobile.application.LocalDiagnostics
import apf.mobile.application.LocalPreferences
import apf.mobile.application.PackRecipeProbe
import apf.mobile.application.OfflineDownloads
import apf.mobile.application.ensureAnonymousIdentity
import apf.mobile.presentation.designsystem.components.ApfScaffold
import apf.mobile.presentation.designsystem.theme.ApfTheme
import apf.mobile.presentation.navigation.*
import apf.mobile.presentation.features.catalog.CatalogRoute
import apf.mobile.presentation.features.catalog.CatalogStateHolder
import apf.mobile.presentation.features.deeplink.ParkDeepLinkScreen
import apf.mobile.presentation.features.home.HomeScreen
import apf.mobile.presentation.features.settings.AppearanceScreen
import kotlinx.coroutines.flow.collect

/** A validated deep link whose park detail is still loading. The original
 * URL is retained verbatim so the Web fallback keeps its slug: the public
 * Web route is `/{lang}/park/{id}/{slug}` and has no slugless variant. */
private data class PendingDeepLink(val parkId: String, val language: String, val rawUrl: String)

@Composable
internal fun ApfShell(
    environment: Environment, version: String, preferences: LocalPreferences,
    browse: BrowseParks, onAppearanceChanged: (Boolean) -> Unit = {},
    systemBack: @Composable (Boolean, () -> Unit) -> Unit = { _, _ -> },
    diagnostics: LocalDiagnostics? = null,
    packRecipeProbe: PackRecipeProbe? = null,
    offlineDownloads: OfflineDownloads? = null,
    deepLinkUrl: String? = null,
    onDeepLinkConsumed: () -> Unit = {},
    onOpenWebUrl: ((String) -> Unit)? = null,
) {
    var appearance by remember(preferences) { mutableStateOf(Appearance.fromStored(preferences.readAppearance())) }
    var onboarding by remember(preferences) { mutableStateOf(!preferences.onboardingDismissed()) }
    LaunchedEffect(preferences) { ensureAnonymousIdentity(preferences) }
    var navigation by remember(preferences) { mutableStateOf(NavigationSnapshot.decode(preferences.readNavigation())) }
    val destination = Destination.fromStored(navigation.route)
    val listState = rememberLazyListState(navigation.listIndex, navigation.listOffset)
    val detailState = rememberLazyListState(navigation.detailIndex, navigation.detailOffset)
    val session = remember(browse) { CatalogStateHolder(browse) }
    val pilot = if (environment == Environment.DEV) offlineDownloads else null

    fun save(next: NavigationSnapshot) {
        val normalized = next.normalized()
        if (navigation == normalized) return
        navigation = normalized
        preferences.writeNavigation(NavigationSnapshot.encode(normalized))
    }

    // IMP-026 deep links: a platform-delivered URL is consumed exactly once.
    // A valid park link opens the public park page; anything else, and a
    // valid link whose park yields no public detail (unknown, non-visible,
    // forbidden or unreachable), lands on the dedicated no-disclosure state.
    var deepLinkNoticeUrl by remember { mutableStateOf<String?>(null) }
    var deepLinkNoticeVisible by remember { mutableStateOf(false) }
    var pendingDeepLinkPark by remember { mutableStateOf<PendingDeepLink?>(null) }
    LaunchedEffect(deepLinkUrl) {
        val raw = deepLinkUrl ?: return@LaunchedEffect
        when (val result = ParkDeepLink.parse(raw)) {
            is ParkDeepLinkResult.OpenPark -> {
                deepLinkNoticeVisible = false
                pendingDeepLinkPark = PendingDeepLink(result.parkId, result.language, raw)
                session.resetDetail()
                detailState.requestScrollToItem(0)
                save(navigation.copy(
                    route = Destination.EXPLORE.name, parkId = result.parkId,
                    page = if (navigation.page > 0) navigation.page else 1,
                    detailIndex = 0, detailOffset = 0,
                ))
                session.requestReload()
            }
            ParkDeepLinkResult.Unavailable -> {
                deepLinkNoticeUrl = raw.takeIf { ParkDeepLink.isPublicHostUrl(it) }
                deepLinkNoticeVisible = true
            }
        }
        onDeepLinkConsumed()
    }
    // Leaving the linked park (back, or opening another park) abandons the
    // pending deep link: a later detail result must never be attributed to it.
    LaunchedEffect(navigation.parkId, pendingDeepLinkPark) {
        val pending = pendingDeepLinkPark ?: return@LaunchedEffect
        if (navigation.parkId != pending.parkId) pendingDeepLinkPark = null
    }
    LaunchedEffect(session.detail, pendingDeepLinkPark) {
        val pending = pendingDeepLinkPark ?: return@LaunchedEffect
        val loaded = session.detail ?: return@LaunchedEffect
        // A successful detail for another park is not this link's outcome.
        if (loaded is CatalogResult.Data && loaded.value.park.id != pending.parkId) return@LaunchedEffect
        pendingDeepLinkPark = null
        if (loaded !is CatalogResult.Data) {
            deepLinkNoticeUrl = pending.rawUrl
            deepLinkNoticeVisible = true
            save(navigation.copy(parkId = "", detailIndex = 0, detailOffset = 0))
        }
    }

    fun navigate(next: Destination) {
        // Navigating away always leaves the dedicated deep-link state.
        deepLinkNoticeVisible = false
        save(navigation.navigate(next))
    }
    fun goBack() { save(navigation.back()) }
    fun load(text: String, page: Int) {
        session.resetSearch()
        listState.requestScrollToItem(0)
        save(navigation.copy(submitted = text.trim(), page = page, parkId = "", listIndex = 0, listOffset = 0, detailIndex = 0, detailOffset = 0))
        session.requestReload()
    }
    fun open(id: String) {
        session.resetDetail()
        detailState.requestScrollToItem(0)
        save(navigation.copy(parkId = id, detailIndex = 0, detailOffset = 0))
        session.requestReload()
    }

    // Only the visible explorer owns the request. Leaving cancels it; returning resumes
    // an unfinished request, or uses the completed bounded page already held in memory.
    val submitted = navigation.submitted
    val page = navigation.page
    val parkId = navigation.parkId
    LaunchedEffect(browse, destination, submitted, page, parkId, session.retry) {
        if (destination != Destination.EXPLORE) return@LaunchedEffect
        if (parkId.isNotBlank()) {
            session.loadDetail(parkId) {
                detailState.requestScrollToItem(navigation.detailIndex, navigation.detailOffset)
            }
        } else if (page > 0) {
            session.loadList(submitted, page) {
                listState.requestScrollToItem(navigation.listIndex, navigation.listOffset)
            }
        }
    }

    // Persist scroll only when idle and after a real page/detail is available. Do not
    // overwrite a restored position with the temporary loading-only layout.
    LaunchedEffect(destination, parkId, session.result, session.detail) {
        if (destination != Destination.EXPLORE) return@LaunchedEffect
        val detailVisible = parkId.isNotBlank()
        if (detailVisible && session.detail !is CatalogResult.Data) return@LaunchedEffect
        if (!detailVisible && session.result !is CatalogResult.Data) return@LaunchedEffect
        val state = if (detailVisible) detailState else listState
        snapshotFlow {
            if (state.isScrollInProgress || state.layoutInfo.totalItemsCount == 0) null
            else state.firstVisibleItemIndex to state.firstVisibleItemScrollOffset
        }.collect { position ->
            if (position != null) {
                val next = if (detailVisible) navigation.copy(detailIndex = position.first, detailOffset = position.second)
                    else navigation.copy(listIndex = position.first, listOffset = position.second)
                if (next != navigation) save(next)
            }
        }
    }

    // System back first dismisses the dedicated deep-link state when it is
    // shown; only then does it navigate back underneath.
    systemBack(deepLinkNoticeVisible || destination != Destination.HOME) {
        if (deepLinkNoticeVisible) deepLinkNoticeVisible = false else goBack()
    }
    val dark = appearance.isDark(isSystemInDarkTheme())
    SideEffect { onAppearanceChanged(dark) }
    ApfTheme(dark = dark) {
        ApfScaffold {
            Column(Modifier.fillMaxSize()) {
                Box(Modifier.weight(1f).fillMaxWidth()) {
                    if (deepLinkNoticeVisible) {
                        ParkDeepLinkScreen(deepLinkNoticeUrl, onOpenWebUrl) { deepLinkNoticeVisible = false }
                    } else when (destination) {
                        Destination.HOME -> HomeScreen(environment, version, onboarding, {
                            preferences.dismissOnboarding()
                            onboarding = false
                        }) { navigate(Destination.EXPLORE) }
                        Destination.EXPLORE -> CatalogRoute(environment, version,
                            session.exploreState(navigation.query, navigation.submitted, navigation.page),
                            session.detailState(navigation.parkId), listState, detailState,
                            { save(navigation.copy(query = it.take(80))) }, ::load, ::open, ::goBack,
                            { session.refresh(navigation.parkId.isNotBlank()) }, pilot)
                        Destination.ME -> AppearanceScreen(appearance, if (environment == Environment.DEV) diagnostics else null, version, if (environment == Environment.DEV) packRecipeProbe else null, pilot) { next ->
                            preferences.writeAppearance(next.name)
                            appearance = next
                        }
                        else -> Unit
                    }
                }
                ApfNavigation(destination, ::navigate)
            }
        }
    }
}
