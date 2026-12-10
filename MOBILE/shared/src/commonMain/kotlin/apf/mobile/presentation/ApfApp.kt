package apf.mobile.presentation

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.foundation.isSystemInDarkTheme
import apf.mobile.application.LocalPreferences
import apf.mobile.application.OfflineDownloads
import apf.mobile.application.LocalDiagnostics
import apf.mobile.application.DiagnosticContext
import apf.mobile.application.DiagnosticDeviceProbe
import apf.mobile.application.PackRecipeProbe
import apf.mobile.application.Appearance
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import apf.mobile.application.CatalogResult
import apf.mobile.application.BrowseParks
import androidx.compose.ui.platform.testTag
import apf.mobile.application.Environment
import apf.mobile.domain.ParkPage
import apf.mobile.domain.ParkDetail
import apf.mobile.application.ensureAnonymousIdentity
import kotlinx.coroutines.flow.collect
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.ui.platform.LocalFocusManager
import apf.mobile.resources.*
import org.jetbrains.compose.resources.stringResource

@Composable
fun ApfApp(
    environmentName: String,
    version: String,
    preferences: LocalPreferences,
    onAppearanceChanged: (Boolean) -> Unit = {},
    diagnosticContext: DiagnosticContext = DiagnosticContext(),
    diagnosticProbe: DiagnosticDeviceProbe? = null,
    packRecipeProbe: PackRecipeProbe? = null,
    offlineDownloads: OfflineDownloads? = null,
    systemBack: @Composable (Boolean, () -> Unit) -> Unit = { _, _ -> },
) {
    val environment = remember(environmentName) { Environment.fromName(environmentName) }
    val graph = remember(environment, version, diagnosticContext, diagnosticProbe) {
        AppGraph(environment, version, diagnosticContext, diagnosticProbe)
    }
    graph.diagnostics?.let { DiagnosticProfileEffect(it) }
    DisposableEffect(graph) { onDispose { graph.close() } }
    ApfShell(environment, version, preferences, graph.browse, onAppearanceChanged, systemBack, graph.diagnostics,
        if (environment == Environment.DEV) packRecipeProbe else null,
        if (environment == Environment.DEV) offlineDownloads else null)
}

@Composable
internal fun ApfShell(
    environment: Environment, version: String, preferences: LocalPreferences,
    browse: BrowseParks, onAppearanceChanged: (Boolean) -> Unit = {},
    systemBack: @Composable (Boolean, () -> Unit) -> Unit = { _, _ -> },
    diagnostics: LocalDiagnostics? = null,
    packRecipeProbe: PackRecipeProbe? = null,
    offlineDownloads: OfflineDownloads? = null,
) {
    var appearance by remember(preferences) { mutableStateOf(Appearance.fromStored(preferences.readAppearance())) }
    var onboarding by remember(preferences) { mutableStateOf(!preferences.onboardingDismissed()) }
    LaunchedEffect(preferences) { ensureAnonymousIdentity(preferences) }
    var navigation by remember(preferences) { mutableStateOf(NavigationSnapshot.decode(preferences.readNavigation())) }
    val destination = Destination.fromStored(navigation.route)
    val listState = rememberLazyListState(navigation.listIndex, navigation.listOffset)
    val detailState = rememberLazyListState(navigation.detailIndex, navigation.detailOffset)
    val session = remember(browse) { CatalogSession() }
    val pilot = if (environment == Environment.DEV) offlineDownloads else null
    var retry by remember { mutableStateOf(0) }

    fun save(next: NavigationSnapshot) {
        val normalized = next.normalized()
        if (navigation == normalized) return
        navigation = normalized
        preferences.writeNavigation(NavigationSnapshot.encode(normalized))
    }
    fun navigate(next: Destination) { save(navigation.navigate(next)) }
    fun goBack() { save(navigation.back()) }
    fun load(text: String, page: Int) {
        session.listKey = null
        session.result = null
        session.detailKey = null
        session.detail = null
        listState.requestScrollToItem(0)
        save(navigation.copy(submitted = text.trim(), page = page, parkId = "", listIndex = 0, listOffset = 0, detailIndex = 0, detailOffset = 0))
        retry++
    }
    fun open(id: String) {
        session.detailKey = null
        session.detail = null
        detailState.requestScrollToItem(0)
        save(navigation.copy(parkId = id, detailIndex = 0, detailOffset = 0))
        retry++
    }

    // Only the visible explorer owns the request. Leaving cancels it; returning resumes
    // an unfinished request, or uses the completed bounded page already held in memory.
    val submitted = navigation.submitted
    val page = navigation.page
    val parkId = navigation.parkId
    LaunchedEffect(browse, destination, submitted, page, parkId, retry) {
        if (destination != Destination.EXPLORE) return@LaunchedEffect
        if (parkId.isNotBlank()) {
            if (session.detailKey != parkId) {
                session.detail = null
                session.busy = true
                try {
                    session.detail = browse.detail(parkId)
                    session.detailKey = parkId
                    detailState.requestScrollToItem(navigation.detailIndex, navigation.detailOffset)
                } finally { session.busy = false }
            }
        } else if (page > 0) {
            val request = submitted to page
            if (session.listKey != request) {
                session.result = null
                session.busy = true
                try {
                    session.result = browse.search(submitted, page)
                    session.listKey = request
                    listState.requestScrollToItem(navigation.listIndex, navigation.listOffset)
                } finally { session.busy = false }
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

    systemBack(destination != Destination.HOME, ::goBack)
    val dark = appearance.isDark(isSystemInDarkTheme())
    SideEffect { onAppearanceChanged(dark) }
    ApfTheme(dark = dark) {
        ApfScaffold {
            Column(Modifier.fillMaxSize()) {
                Box(Modifier.weight(1f).fillMaxWidth()) {
                    when (destination) {
                        Destination.HOME -> HomeScreen(environment, version, onboarding, {
                            preferences.dismissOnboarding()
                            onboarding = false
                        }) { navigate(Destination.EXPLORE) }
                        Destination.EXPLORE -> CatalogScreen(environment, version, session, navigation,
                            listState, detailState, { save(navigation.copy(query = it.take(80))) },
                            ::load, ::open, ::goBack, {
                                if (navigation.parkId.isNotBlank()) session.detailKey = null else session.listKey = null
                                retry++
                            }, pilot)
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

internal class CatalogSession {
    var result by mutableStateOf<CatalogResult<ParkPage>?>(null)
    var detail by mutableStateOf<CatalogResult<ParkDetail>?>(null)
    var listKey: Pair<String, Int>? = null
    var detailKey: String? = null
    var busy by mutableStateOf(false)
}

@Composable
private fun CatalogScreen(
    environment: Environment, version: String, session: CatalogSession,
    navigation: NavigationSnapshot, listState: LazyListState, detailState: LazyListState,
    onQueryChange: (String) -> Unit, load: (String, Int) -> Unit, open: (String) -> Unit,
    onBack: () -> Unit, onRetry: () -> Unit,
    pilot: OfflineDownloads? = null,
) {
    val query = navigation.query
    val submitted = navigation.submitted
    val result = session.result
    val detail = session.detail
    val selected = navigation.parkId.isNotBlank()
    val busy = session.busy || (selected && detail == null) || (!selected && navigation.page > 0 && result == null)
    val focus = LocalFocusManager.current
    key(selected) {
        LazyColumn(
            state = if (selected) detailState else listState,
            modifier = Modifier.fillMaxSize().testTag("catalog"),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item { ApfHeading("Amusement Parks Fun", major = true) }
            if (environment != Environment.PRODUCTION) item {
                ApfStatusChip("APF " + environment.label + if (version.isBlank()) "" else " · $version")
            }
            if (selected) {
                item { ApfAction(stringResource(Res.string.back), true, onBack, primary = false, modifier = Modifier.testTag("catalog:back")) }
                if (busy) item { ApfLoading(stringResource(Res.string.loading)) }
                when (val item = detail) {
                    is CatalogResult.Data -> {
                        val park = item.value
                        item { CatalogFreshness(item.fallback, busy, onRetry) }
                        item { ApfHeading(park.park.name, major = true) }
                        if (park.park.location.isNotBlank()) item { Text(park.park.location, color = apfColors.muted) }
                        item {
                            ApfPanel {
                                ApfHeading(stringResource(Res.string.discover))
                                park.attractions?.let { Text(stringResource(Res.string.attractions, it)) }
                                park.shows?.let { Text(stringResource(Res.string.shows, it)) }
                                park.restaurants?.let { Text(stringResource(Res.string.restaurants, it)) }
                                park.shops?.let { Text(stringResource(Res.string.shops, it)) }
                                if (listOf(park.attractions, park.shows, park.restaurants, park.shops).all { it == null })
                                    ApfStatus(stringResource(Res.string.no_stats))
                            }
                        }
                        if (pilot != null && pilot.parkId == park.park.id) item {
                            PilotDownloadPanel(pilot)
                        }
                        item { Text(stringResource(Res.string.source), style = MaterialTheme.typography.labelMedium, color = apfColors.muted) }
                    }
                    null -> Unit
                    else -> item { ApfStatus(message(item), error = true); ApfAction(stringResource(Res.string.retry), !busy, onRetry) }
                }
            } else {
                item { ApfHeading(stringResource(Res.string.explore)) }
                item { ApfField(query, onQueryChange, stringResource(Res.string.park_name), !busy, modifier = Modifier.testTag("catalog:query")) }
                item {
                    ApfAction(if (query.isBlank()) stringResource(Res.string.show_parks) else stringResource(Res.string.search),
                        !busy && environment.baseUrl != null, { focus.clearFocus(); load(query, 1) }, modifier = Modifier.fillMaxWidth().testTag("catalog:search"))
                }
                if (environment.baseUrl == null) item { ApfStatus(stringResource(Res.string.staging_missing)) }
                if (busy) item { ApfLoading(stringResource(Res.string.loading)) }
                when (val current = result) {
                    is CatalogResult.Data -> {
                        val page = current.value
                        item { CatalogFreshness(current.fallback, busy, onRetry) }
                        if (page.parks.isEmpty()) item { ApfStatus(stringResource(Res.string.no_parks)) }
                        else {
                            item { ApfStatusChip(page.totalPages?.let { stringResource(Res.string.page_total, page.page, it) } ?: stringResource(Res.string.page, page.page)) }
                            items(page.parks, key = { "park:" + it.id }) { park ->
                                ApfListEntry(park.name, park.location, !busy, modifier = Modifier.testTag("catalog:park:" + park.id)) { open(park.id) }
                            }
                        }
                        item {
                            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                ApfAction(stringResource(Res.string.previous), !busy && page.page > 1, { load(submitted, page.page - 1) },
                                    primary = false, modifier = Modifier.fillMaxWidth())
                                ApfAction(stringResource(Res.string.next), !busy && page.page < 100000 &&
                                    (page.totalPages?.let { page.page < it } ?: (page.parks.size == 20)),
                                    { load(submitted, page.page + 1) }, primary = false, modifier = Modifier.fillMaxWidth())
                            }
                        }
                    }
                    null -> if (!busy) item { ApfStatus(stringResource(Res.string.intro)) }
                    else -> item { ApfStatus(message(current), error = true); ApfAction(stringResource(Res.string.retry), !busy, onRetry) }
                }
            }
        }
    }
}
@Composable
private fun message(result: CatalogResult<*>): String = when (result) {
    is CatalogResult.HttpError -> when (result.status) {
        429 -> result.retryAfterSeconds?.let { stringResource(Res.string.rate_limit_delay, it.toInt()) }
            ?: stringResource(Res.string.rate_limit)
        503 -> stringResource(Res.string.service_unavailable)
        502, 504 -> stringResource(Res.string.server_unavailable)
        else -> stringResource(Res.string.http_error, result.status)
    }
    CatalogResult.Restricted.MAINTENANCE -> stringResource(Res.string.catalog_maintenance)
    CatalogResult.Restricted.UPDATE_REQUIRED -> stringResource(Res.string.catalog_update_required)
    CatalogResult.Restricted.CATALOG_DISABLED -> stringResource(Res.string.catalog_disabled)
    CatalogResult.NetworkError -> stringResource(Res.string.network_error)
    CatalogResult.InvalidResponse -> stringResource(Res.string.invalid_response)
    CatalogResult.Unconfigured -> stringResource(Res.string.unconfigured)
    is CatalogResult.Data -> ""
}

@Composable
private fun CatalogFreshness(fallback: CatalogResult<Nothing>?, busy: Boolean, onRefresh: () -> Unit) {
    if (fallback != null) {
        ApfPanel {
            ApfStatus(stringResource(Res.string.cached_catalog))
            ApfStatus(message(fallback), error = true)
            ApfAction(stringResource(Res.string.retry), !busy, onRefresh, primary = false)
        }
    } else {
        ApfAction(stringResource(Res.string.refresh_catalog), !busy, onRefresh, primary = false)
    }
}
