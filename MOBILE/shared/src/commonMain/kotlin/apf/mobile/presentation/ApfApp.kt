package apf.mobile.presentation

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.foundation.isSystemInDarkTheme
import apf.mobile.application.LocalPreferences
import apf.mobile.application.Appearance
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import apf.mobile.application.CatalogResult
import apf.mobile.application.Environment
import apf.mobile.domain.ParkPage
import apf.mobile.domain.ParkDetail
import kotlinx.coroutines.launch
import apf.mobile.resources.*
import org.jetbrains.compose.resources.stringResource

@Composable
fun ApfApp(environmentName: String, version: String, preferences: LocalPreferences) {
    val environment = remember(environmentName) { Environment.fromName(environmentName) }
    val graph = remember(environment) { AppGraph(environment) }
    DisposableEffect(graph) { onDispose { graph.close() } }
    var appearance by remember(preferences) { mutableStateOf(Appearance.fromStored(preferences.readAppearance())) }
    val catalog = remember(graph) { CatalogSession() }
    val scope = rememberCoroutineScope()
    val holder = rememberSaveableStateHolder()
    var route by rememberSaveable { mutableStateOf(Destination.HOME.name) }
    val destination = Destination.fromStored(route)
    fun navigate(next: Destination) { if (next.available) route = next.name }
    ApfTheme(dark = appearance.isDark(isSystemInDarkTheme())) {
        ApfScaffold {
            Column(Modifier.fillMaxSize()) {
                Box(Modifier.weight(1f).fillMaxWidth()) {
                    holder.SaveableStateProvider(destination.name) {
                        when (destination) {
                            Destination.HOME -> HomeScreen(environment, version) { navigate(Destination.EXPLORE) }
                            Destination.EXPLORE -> CatalogScreen(graph, environment, version, catalog, scope)
                            Destination.ME -> AppearanceScreen(appearance) { next ->
                                preferences.writeAppearance(next.name)
                                appearance = next
                            }
                            else -> Unit
                        }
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
    var selected by mutableStateOf(false)
    var busy by mutableStateOf(false)
}

@Composable
private fun CatalogScreen(graph: AppGraph, environment: Environment, version: String, session: CatalogSession, scope: kotlinx.coroutines.CoroutineScope) {
    var query by rememberSaveable { mutableStateOf("") }
    var submitted by rememberSaveable { mutableStateOf("") }
    val result = session.result
    val detail = session.detail
    val selected = session.selected
    val busy = session.busy
    val listState = rememberLazyListState()
    val detailState = rememberLazyListState()
    fun load(text: String, page: Int) {
        if (session.busy) return
        session.busy = true
        submitted = text.trim()
        session.selected = false
        session.detail = null
        scope.launch {
            try {
                session.result = graph.browse.search(text, page)
                listState.scrollToItem(0)
            }
            finally { session.busy = false }
        }
    }
    fun open(id: String) {
        if (session.busy) return
        session.busy = true
        session.selected = true
        session.detail = null
        scope.launch {
            try {
                detailState.scrollToItem(0)
                session.detail = graph.browse.detail(id)
            }
            finally { session.busy = false }
        }
    }
    key(selected) {
        LazyColumn(
            state = if (selected) detailState else listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item { ApfHeading("Amusement Parks Fun", major = true) }
            if (environment != Environment.PRODUCTION) item {
                ApfStatusChip("APF " + environment.label + if (version.isBlank()) "" else " · $version")
            }
            if (selected) {
                item { ApfAction(stringResource(Res.string.back), !busy, { session.selected = false }, primary = false) }
                if (busy) item { ApfLoading(stringResource(Res.string.loading)) }
                when (val item = detail) {
                    is CatalogResult.Data -> {
                        val park = item.value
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
                        item { Text(stringResource(Res.string.source), style = MaterialTheme.typography.labelMedium, color = apfColors.muted) }
                    }
                    null -> Unit
                    else -> item { ApfStatus(message(item), error = true) }
                }
            } else {
                item { ApfHeading(stringResource(Res.string.explore)) }
                item { ApfField(query, { query = it.take(80) }, stringResource(Res.string.park_name), !busy) }
                item {
                    ApfAction(if (query.isBlank()) stringResource(Res.string.show_parks) else stringResource(Res.string.search),
                        !busy && environment.baseUrl != null, { load(query, 1) }, modifier = Modifier.fillMaxWidth())
                }
                if (environment.baseUrl == null) item { ApfStatus(stringResource(Res.string.staging_missing)) }
                if (busy) item { ApfLoading(stringResource(Res.string.loading)) }
                when (val current = result) {
                    is CatalogResult.Data -> {
                        val page = current.value
                        if (page.parks.isEmpty()) item { ApfStatus(stringResource(Res.string.no_parks)) }
                        else {
                            item { ApfStatusChip(page.totalPages?.let { stringResource(Res.string.page_total, page.page, it) } ?: stringResource(Res.string.page, page.page)) }
                            items(page.parks, key = { "park:" + it.id }) { park ->
                                ApfListEntry(park.name, park.location, !busy) { open(park.id) }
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
                    null -> item { ApfStatus(stringResource(Res.string.intro)) }
                    else -> item { ApfStatus(message(current), error = true) }
                }
            }
        }
    }
}
@Composable
private fun message(result: CatalogResult<*>): String = when (result) {
    is CatalogResult.HttpError -> stringResource(Res.string.http_error, result.status)
    CatalogResult.NetworkError -> stringResource(Res.string.network_error)
    CatalogResult.InvalidResponse -> stringResource(Res.string.invalid_response)
    CatalogResult.Unconfigured -> stringResource(Res.string.unconfigured)
    is CatalogResult.Data -> ""
}
