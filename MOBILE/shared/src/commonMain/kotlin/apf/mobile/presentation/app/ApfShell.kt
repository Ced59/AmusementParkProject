package apf.mobile.presentation.app

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import apf.mobile.application.Appearance
import apf.mobile.application.BrowseParks
import apf.mobile.application.CatalogResult
import apf.mobile.application.Environment
import apf.mobile.application.ParkFilters
import apf.mobile.application.SearchCategory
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
import apf.mobile.presentation.features.explore.ExploreMode
import apf.mobile.presentation.features.downloads.PilotLocationStateHolder
import apf.mobile.presentation.features.home.HomeScreen
import apf.mobile.presentation.features.radar.RadarCenter
import apf.mobile.presentation.features.radar.RadarCenterSource
import apf.mobile.presentation.features.radar.RadarMode
import apf.mobile.presentation.features.radar.RadarStateHolder
import apf.mobile.presentation.features.settings.AppearanceScreen
import apf.mobile.presentation.features.visit.VisitDashboardPanel
import apf.mobile.presentation.features.visit.VisitDashboardStateHolder
import apf.mobile.presentation.features.visit.VisitHomePanel
import apf.mobile.presentation.features.visit.VisitResumeBar
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch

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
    // IMP-037 (revue Codex) : la fiche élément a son propre état de
    // défilement, distinct de celui de la fiche parc. L'ouvrir ne fait
    // plus défiler l'état du parc, dont la position — vive et persistée —
    // est retrouvée intacte au retour.
    val itemState = rememberLazyListState(navigation.itemIndex, navigation.itemOffset)
    val session = remember(browse) { CatalogStateHolder(browse) }
    val pilot = if (environment == Environment.DEV) offlineDownloads else null
    // IMP-028: the shell owns the field dashboard holder — and through it
    // the single visit-session holder — so the home dashboard, the resume
    // bar and the « Moi » surfaces all share one session state, recovered
    // locally at shell start after a process kill (MOB-APP-02). Loading
    // creates nothing and needs no pack or network.
    val shellScope = rememberCoroutineScope()
    val visitDashboard = remember(pilot, shellScope) {
        pilot?.let { VisitDashboardStateHolder(it, shellScope) }
    }
    DisposableEffect(visitDashboard) { onDispose { visitDashboard?.close() } }
    LaunchedEffect(visitDashboard) { visitDashboard?.load() }
    // IMP-036: the world radar holder and its foreground-location holder
    // live in the shell like the catalog holder; the radar screen is a
    // pure rendering of their state. The location holder is the IMP-024
    // one, reused — the position stays in memory, never persisted.
    val radar = remember(browse, shellScope) { RadarStateHolder(browse, shellScope) }
    val radarLocationHolder = remember { PilotLocationStateHolder() }
    val radarListState = rememberLazyListState()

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
    // The four fields are saveable so a recreation restores the notice and
    // the pending metadata without replaying the consumed intent; every
    // transition goes through the pure ParkDeepLinkStateMachine.
    var deepNoticeUrl by rememberSaveable { mutableStateOf<String?>(null) }
    var deepNoticeVisible by rememberSaveable { mutableStateOf(false) }
    var deepPendingParkId by rememberSaveable { mutableStateOf<String?>(null) }
    var deepPendingRawUrl by rememberSaveable { mutableStateOf<String?>(null) }
    fun deepState() = ParkDeepLinkUiState(deepNoticeUrl, deepNoticeVisible, deepPendingParkId, deepPendingRawUrl)
    fun applyDeep(next: ParkDeepLinkUiState) {
        deepNoticeUrl = next.noticeUrl
        deepNoticeVisible = next.noticeVisible
        deepPendingParkId = next.pendingParkId
        deepPendingRawUrl = next.pendingRawUrl
    }
    LaunchedEffect(deepLinkUrl) {
        val raw = deepLinkUrl ?: return@LaunchedEffect
        val (next, result) = ParkDeepLinkStateMachine.consume(deepState(), raw)
        applyDeep(next)
        if (result is ParkDeepLinkResult.OpenPark) {
            session.resetDetail()
            detailState.requestScrollToItem(0)
            save(navigation.copy(
                route = Destination.EXPLORE.name, parkId = result.parkId, standaloneId = "", itemId = "",
                page = if (navigation.page > 0) navigation.page else 1,
                detailIndex = 0, detailOffset = 0, itemIndex = 0, itemOffset = 0,
            ))
            session.requestReload()
        }
        onDeepLinkConsumed()
    }
    LaunchedEffect(navigation.parkId, deepPendingParkId) {
        applyDeep(ParkDeepLinkStateMachine.onNavigationParkChanged(deepState(), navigation.parkId))
    }
    LaunchedEffect(session.detail, deepPendingParkId) {
        val loaded = session.detail ?: return@LaunchedEffect
        val (next, raiseNotice) = ParkDeepLinkStateMachine.onDetailResult(
            deepState(),
            isData = loaded is CatalogResult.Data,
            loadedParkId = if (loaded is CatalogResult.Data) loaded.value.park.id else null,
        )
        applyDeep(next)
        if (raiseNotice) save(navigation.copy(parkId = "", detailIndex = 0, detailOffset = 0))
    }

    fun navigate(next: Destination) {
        // Navigating away always leaves the dedicated deep-link state.
        deepNoticeVisible = false
        save(navigation.navigate(next))
    }
    fun goBack() { save(navigation.back()) }
    fun load(text: String, page: Int) {
        session.resetSearch()
        listState.requestScrollToItem(0)
        save(navigation.copy(submitted = text.trim(), page = page, parkId = "", standaloneId = "", itemId = "", listIndex = 0, listOffset = 0, detailIndex = 0, detailOffset = 0, itemIndex = 0, itemOffset = 0))
        session.requestReload()
    }
    fun loadSearch(text: String, page: Int) {
        session.resetSearch()
        listState.requestScrollToItem(0)
        save(navigation.copy(submitted = text.trim(), page = page, parkId = "", standaloneId = "", itemId = "", listIndex = 0, listOffset = 0, detailIndex = 0, detailOffset = 0, itemIndex = 0, itemOffset = 0))
        session.requestReload()
    }
    fun open(id: String) {
        session.resetDetail()
        detailState.requestScrollToItem(0)
        save(navigation.copy(parkId = id, standaloneId = "", itemId = "", detailIndex = 0, detailOffset = 0, itemIndex = 0, itemOffset = 0))
        session.requestReload()
    }
    fun openStandalone(id: String) {
        session.resetStandalone()
        detailState.requestScrollToItem(0)
        save(navigation.copy(standaloneId = id, parkId = "", itemId = "", detailIndex = 0, detailOffset = 0, itemIndex = 0, itemOffset = 0))
        session.requestReload()
    }
    fun openItem(id: String) {
        session.resetItem()
        itemState.requestScrollToItem(0)
        // Only the item's own scroll fields are reset: the park page
        // underneath keeps its live and persisted position (Codex review).
        save(navigation.copy(itemId = id, itemIndex = 0, itemOffset = 0))
        session.requestReload()
    }
    // IMP-035 explorer controls: mode, category and chip filters only rewrite
    // the snapshot; the loading effect below owns the resulting request.
    fun changeMode(mode: ExploreMode) {
        save(navigation.copy(
            mode = if (mode == ExploreMode.GLOBAL) NavigationSnapshot.MODE_GLOBAL else NavigationSnapshot.MODE_PARKS,
            page = if (navigation.page > 0) 1 else 0, parkId = "", standaloneId = "",
            listIndex = 0, listOffset = 0, detailIndex = 0, detailOffset = 0,
        ))
    }
    fun changeCategory(category: SearchCategory?) {
        save(navigation.copy(category = category?.wire ?: "",
            page = if (navigation.page > 0) 1 else 0, listIndex = 0, listOffset = 0))
    }
    fun changeFilters(filters: ParkFilters) {
        // The country draft is edited separately and deliberately not
        // overwritten here: filters.countryCode is derived from it.
        save(navigation.copy(
            filterType = filters.type?.wire ?: "",
            filterRegion = filters.region?.wire ?: "",
            filterAudience = filters.audience?.wire ?: "",
            filterStatus = filters.status?.wire ?: "",
            filterClosed = filters.closed.wire ?: "",
            page = if (navigation.page > 0) 1 else 0, listIndex = 0, listOffset = 0,
        ))
    }
    fun resetFilters() {
        save(navigation.copy(
            filterType = "", filterRegion = "", filterCountry = "", filterAudience = "",
            filterStatus = "", filterClosed = "",
            page = if (navigation.page > 0) 1 else 0, listIndex = 0, listOffset = 0,
        ))
    }
    fun changeCountry(raw: String) {
        val next = raw.filter { it.isLetter() }.uppercase().take(2)
        // The country filter takes effect as soon as the two-letter code is
        // complete, and stops applying as soon as it is erased. Like every
        // other filter change, that restarts pagination instead of asking
        // for the current page of another country (Codex review, IMP-035).
        val effective = next.takeIf { it.length == 2 }
        if (effective != navigation.filters().countryCode) {
            save(navigation.copy(filterCountry = next,
                page = if (navigation.page > 0) 1 else 0, listIndex = 0, listOffset = 0))
        } else {
            save(navigation.copy(filterCountry = next))
        }
    }
    // IMP-036 radar transitions: every change writes the snapshot (so a
    // process kill restores the radar as it was) and drives the holder.
    fun radarCenterOf(snapshot: NavigationSnapshot): RadarCenter? =
        snapshot.radarCenter()?.let { (latitude, longitude) ->
            RadarCenter(
                latitude, longitude, snapshot.radarCenterLabel,
                when (snapshot.radarCenterSource) {
                    "PLACE" -> RadarCenterSource.PLACE
                    "POSITION" -> RadarCenterSource.POSITION
                    else -> RadarCenterSource.MAP
                },
            )
        }
    fun openRadar() {
        radar.restore(
            navigation.radarQuery, radarCenterOf(navigation), navigation.radarRadiusKm,
            if (navigation.radarMode == NavigationSnapshot.RADAR_MODE_LIST) RadarMode.LIST else RadarMode.MAP,
        )
        save(navigation.copy(radarOpen = true, parkId = "", standaloneId = "", itemId = ""))
    }
    fun radarQueryChange(query: String) {
        radar.setQuery(query)
        save(navigation.copy(radarQuery = query.take(80)))
    }
    fun radarPlaceSearch() {
        // Suggestions only: the world point set behind the map is a
        // separate load and is never filtered by the query (IMP-036).
        radar.searchPlaces()
    }
    fun radarPickPlace(point: apf.mobile.domain.ParkMapPoint) {
        val center = RadarCenter(point.latitude, point.longitude, point.name, RadarCenterSource.PLACE)
        radar.useCenter(center)
        save(navigation.copy(
            radarCenterLat = point.latitude, radarCenterLon = point.longitude,
            radarCenterLabel = point.name, radarCenterSource = "PLACE",
        ))
    }
    fun radarCenterChosen(center: RadarCenter) {
        radar.useCenter(center)
        if (center.source == RadarCenterSource.POSITION) {
            // The GPS position is never persisted (IMP-024 guarantee,
            // Codex review): the centre lives in the holder for this
            // session only, and any previously persisted centre is
            // cleared from the snapshot.
            save(navigation.copy(
                radarCenterLat = 0.0, radarCenterLon = 0.0,
                radarCenterLabel = "", radarCenterSource = "",
            ))
        } else {
            save(navigation.copy(
                radarCenterLat = center.latitude, radarCenterLon = center.longitude,
                radarCenterLabel = center.label,
                radarCenterSource = when (center.source) {
                    RadarCenterSource.PLACE -> "PLACE"
                    RadarCenterSource.POSITION -> "POSITION"
                    RadarCenterSource.MAP -> "MAP"
                },
            ))
        }
    }
    fun openRadarPark(id: String) {
        // A radar selection must work on a fresh installation too:
        // normalized() only keeps a parkId when a catalogue page exists
        // (page > 0), so the radar claims page 1 the way the deep-link
        // flow does, instead of silently dropping the selection
        // (Codex review).
        session.resetDetail()
        detailState.requestScrollToItem(0)
        save(navigation.copy(
            parkId = id, standaloneId = "", itemId = "",
            page = if (navigation.page > 0) navigation.page else 1,
            detailIndex = 0, detailOffset = 0, itemIndex = 0, itemOffset = 0,
        ))
        session.requestReload()
    }
    fun radarRadiusChange(radiusKm: Int) {
        radar.useRadius(radiusKm)
        save(navigation.copy(radarRadiusKm = radiusKm))
    }
    fun radarModeChange(mode: RadarMode) {
        radar.setMode(mode)
        save(navigation.copy(
            radarMode = if (mode == RadarMode.LIST) NavigationSnapshot.RADAR_MODE_LIST
            else NavigationSnapshot.RADAR_MODE_MAP,
        ))
    }
    fun radarMapUnavailable() {
        radar.onMapUnavailable()
        save(navigation.copy(radarMode = NavigationSnapshot.RADAR_MODE_LIST))
    }

    fun retryVisible() {
        when {
            navigation.radarOpen && navigation.parkId.isBlank() &&
                navigation.standaloneId.isBlank() && navigation.itemId.isBlank() -> {
                radar.retryPoints()
                radar.retryResults()
            }
            navigation.itemId.isNotBlank() -> session.refreshItem()
            navigation.standaloneId.isNotBlank() -> session.refreshStandalone()
            navigation.parkId.isNotBlank() -> session.refresh(true)
            navigation.mode == NavigationSnapshot.MODE_GLOBAL -> session.refreshSearch()
            else -> session.refresh(false)
        }
    }

    // Only the visible explorer owns the request. Leaving cancels it; returning resumes
    // an unfinished request, or uses the completed bounded page already held in memory.
    // The filters are an effect key on purpose: completing the two-letter
    // country code changes them and applies the filter without another tap.
    val submitted = navigation.submitted
    val page = navigation.page
    val parkId = navigation.parkId
    val standaloneId = navigation.standaloneId
    val itemId = navigation.itemId
    val exploreMode = if (navigation.mode == NavigationSnapshot.MODE_GLOBAL) ExploreMode.GLOBAL else ExploreMode.PARKS
    val filters = navigation.filters()
    val category = navigation.searchCategory()
    LaunchedEffect(browse, destination, submitted, page, parkId, standaloneId, itemId, exploreMode, filters, category, session.retry) {
        if (destination != Destination.EXPLORE) return@LaunchedEffect
        when {
            itemId.isNotBlank() -> session.loadItem(itemId) {
                itemState.requestScrollToItem(navigation.itemIndex, navigation.itemOffset)
            }
            standaloneId.isNotBlank() -> session.loadStandalone(standaloneId) {
                detailState.requestScrollToItem(navigation.detailIndex, navigation.detailOffset)
            }
            parkId.isNotBlank() -> session.loadDetail(parkId) {
                detailState.requestScrollToItem(navigation.detailIndex, navigation.detailOffset)
            }
            page > 0 && exploreMode == ExploreMode.GLOBAL -> session.loadSearch(submitted, category, page) {
                listState.requestScrollToItem(navigation.listIndex, navigation.listOffset)
            }
            page > 0 -> session.loadList(submitted, filters, page) {
                listState.requestScrollToItem(navigation.listIndex, navigation.listOffset)
            }
        }
    }
    // IMP-036: opening the radar — by the entry button or by a restored
    // route after process death — first re-initializes the holder from
    // the decoded snapshot (query, centre, radius, mode), then loads
    // its world points for the current place query (the holder reuses
    // a completed load for the same query; the geo results load from
    // the centre actions themselves). restore() is guarded: an
    // already-loaded result set is never reloaded (Codex review).
    var radarRestored by remember { mutableStateOf(false) }
    LaunchedEffect(destination, navigation.radarOpen) {
        if (destination == Destination.EXPLORE && navigation.radarOpen) {
            if (!radarRestored) {
                radarRestored = true
                radar.restore(
                    navigation.radarQuery, radarCenterOf(navigation), navigation.radarRadiusKm,
                    if (navigation.radarMode == NavigationSnapshot.RADAR_MODE_LIST) RadarMode.LIST else RadarMode.MAP,
                )
            }
            radar.loadPoints()
        }
    }

    // IMP-037: the practical sections follow the loaded detail — pricing is
    // requested only when the summary advertises a current pricing document.
    val detailData = (session.detail as? CatalogResult.Data)?.value
    LaunchedEffect(parkId, detailData, session.retry) {
        val loaded = detailData ?: return@LaunchedEffect
        if (loaded.park.id != parkId) return@LaunchedEffect
        session.loadPractice(parkId, loaded.hasCurrentPricing)
    }

    // IMP-037: the stored park-page scroll position may sit inside the
    // practical sections, which settle after the detail summary. Keep the
    // target until every section has settled (success or failure), restore
    // it then, and only afterwards let the collector below save positions
    // again: an interim clamped position must never overwrite the stored
    // one (Codex review).
    val practiceSettled = detailData != null && detailData.park.id == parkId &&
        session.hours != null && session.items != null &&
        (!detailData.hasCurrentPricing || session.pricing != null)
    var practiceRestoredFor by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(parkId, practiceSettled) {
        if (parkId.isNotBlank() && practiceSettled && practiceRestoredFor != parkId) {
            practiceRestoredFor = parkId
            detailState.requestScrollToItem(navigation.detailIndex, navigation.detailOffset)
        }
    }

    // Persist scroll only when idle and after a real page/detail is available. Do not
    // overwrite a restored position with the temporary loading-only layout.
    LaunchedEffect(destination, parkId, standaloneId, itemId, exploreMode, session.result, session.searchResult, session.detail, session.standalone, session.item, session.hours, session.items, session.pricing) {
        if (destination != Destination.EXPLORE) return@LaunchedEffect
        val detailVisible = parkId.isNotBlank() || standaloneId.isNotBlank() || itemId.isNotBlank()
        if (itemId.isNotBlank() && session.item !is CatalogResult.Data) return@LaunchedEffect
        if (standaloneId.isNotBlank() && session.standalone !is CatalogResult.Data) return@LaunchedEffect
        if (standaloneId.isBlank() && itemId.isBlank() && detailVisible && session.detail !is CatalogResult.Data) return@LaunchedEffect
        // On the park page, no position is saved until the practical
        // sections have settled (see practiceSettled above).
        if (parkId.isNotBlank() && standaloneId.isBlank() && itemId.isBlank() && !practiceSettled) return@LaunchedEffect
        // In global mode the visible list is the search result, not the park
        // list result (submitting a search clears it): gate scroll
        // persistence on the active mode's result (Codex review, IMP-035).
        if (!detailVisible) {
            val listResult = if (exploreMode == ExploreMode.GLOBAL) session.searchResult else session.result
            if (listResult !is CatalogResult.Data) return@LaunchedEffect
        }
        // Each visible page owns its scroll state and its snapshot
        // fields: the item page writes itemIndex/itemOffset, never the
        // park page's detailIndex/detailOffset (Codex review, IMP-037).
        val itemVisible = itemId.isNotBlank()
        val state = when {
            itemVisible -> itemState
            detailVisible -> detailState
            else -> listState
        }
        snapshotFlow {
            if (state.isScrollInProgress || state.layoutInfo.totalItemsCount == 0) null
            else state.firstVisibleItemIndex to state.firstVisibleItemScrollOffset
        }.collect { position ->
            if (position != null) {
                val next = when {
                    itemVisible -> navigation.copy(itemIndex = position.first, itemOffset = position.second)
                    detailVisible -> navigation.copy(detailIndex = position.first, detailOffset = position.second)
                    else -> navigation.copy(listIndex = position.first, listOffset = position.second)
                }
                if (next != navigation) save(next)
            }
        }
    }

    // System back first dismisses the dedicated deep-link state when it is
    // shown; only then does it navigate back underneath.
    systemBack(deepNoticeVisible || destination != Destination.HOME) {
        if (deepNoticeVisible) deepNoticeVisible = false else goBack()
    }
    val dark = appearance.isDark(isSystemInDarkTheme())
    SideEffect { onAppearanceChanged(dark) }
    ApfTheme(dark = dark) {
        ApfScaffold {
            Column(Modifier.fillMaxSize()) {
                Box(Modifier.weight(1f).fillMaxWidth()) {
                    if (deepNoticeVisible) {
                        ParkDeepLinkScreen(deepNoticeUrl, onOpenWebUrl) { deepNoticeVisible = false }
                    } else when (destination) {
                        Destination.HOME -> HomeScreen(environment, version, onboarding, {
                            preferences.dismissOnboarding()
                            onboarding = false
                        }, { navigate(Destination.EXPLORE) }) {
                            visitDashboard?.let { dashboard ->
                                VisitDashboardPanel(dashboard) { navigate(Destination.ME) }
                                // Train 0.3 lot 3: when no visit exists,
                                // the dashboard renders nothing and the
                                // entry panel takes the slot instead —
                                // exactly one of the two is ever visible
                                // (see visitHomeSection).
                                VisitHomePanel(dashboard,
                                    { navigate(Destination.ME) },
                                    { navigate(Destination.EXPLORE) })
                            }
                        }
                        Destination.EXPLORE -> CatalogRoute(environment, version,
                            session.exploreState(navigation.query, navigation.submitted, navigation.page,
                                exploreMode, filters, navigation.filterCountry, category),
                            session.detailState(navigation.parkId), session.standaloneState(navigation.standaloneId),
                            session.itemState(navigation.itemId),
                            listState, detailState, itemState,
                            { save(navigation.copy(query = it.take(80))) }, ::load, ::loadSearch,
                            ::changeMode, ::changeFilters, ::resetFilters, ::changeCountry, ::changeCategory,
                            ::open, ::openStandalone, ::openItem,
                            { shellScope.launch { session.loadMoreItems(navigation.parkId) } },
                            ::goBack, ::retryVisible, pilot, onOpenWebUrl,
                            radarOpen = navigation.radarOpen,
                            radar = radar.state,
                            radarListState = radarListState,
                            radarLocationHolder = radarLocationHolder,
                            onOpenRadar = ::openRadar,
                            onRadarQueryChange = ::radarQueryChange,
                            onRadarPlaceSearch = ::radarPlaceSearch,
                            onRadarPickPlace = ::radarPickPlace,
                            onRadarCenterChosen = ::radarCenterChosen,
                            onRadarRadiusChange = ::radarRadiusChange,
                            onRadarModeChange = ::radarModeChange,
                            onRadarOpenPark = ::openRadarPark,
                            onRadarLoadMore = { radar.loadMore() },
                            onRadarRetryResults = { radar.retryResults() },
                            onRadarRefreshResults = { radar.refreshResults() },
                            onRadarRetryPoints = { radar.retryPoints() },
                            onRadarMapUnavailable = ::radarMapUnavailable)
                        Destination.ME -> AppearanceScreen(appearance, if (environment == Environment.DEV) diagnostics else null, version, if (environment == Environment.DEV) packRecipeProbe else null, pilot, visitDashboard?.sessionHolder) { next ->
                            preferences.writeAppearance(next.name)
                            appearance = next
                        }
                        else -> Unit
                    }
                }
                // IMP-028: contextual resume bar only where the session is
                // not already on screen — never on HOME (dashboard card) or
                // ME (full panel): no double floating bar.
                if (destination == Destination.EXPLORE) {
                    visitDashboard?.let { dashboard ->
                        VisitResumeBar(dashboard) { navigate(Destination.ME) }
                    }
                }
                ApfNavigation(destination, ::navigate)
            }
        }
    }
}
