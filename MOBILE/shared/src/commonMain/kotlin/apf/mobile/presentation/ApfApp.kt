package apf.mobile.presentation

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.*
import androidx.compose.runtime.*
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
fun ApfApp(environmentName: String, version: String) {
    val environment = remember(environmentName) { Environment.fromName(environmentName) }
    val graph = remember(environment) { AppGraph(environment) }
    DisposableEffect(graph) { onDispose { graph.close() } }
    ApfTheme { ApfScaffold { CatalogScreen(graph, environment, version) } }
}

@Composable
private fun CatalogScreen(graph: AppGraph, environment: Environment, version: String) {
    val scope = rememberCoroutineScope()
    var query by remember { mutableStateOf("") }
    var submitted by remember { mutableStateOf("") }
    var result by remember { mutableStateOf<CatalogResult<ParkPage>?>(null) }
    var detail by remember { mutableStateOf<CatalogResult<ParkDetail>?>(null) }
    var selected by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    val listState = rememberLazyListState()
    val detailState = rememberLazyListState()
    fun load(text: String, page: Int) {
        if (busy) return
        busy = true
        submitted = text.trim()
        selected = false
        detail = null
        scope.launch {
            try {
                result = graph.browse.search(text, page)
                listState.scrollToItem(0)
            }
            finally { busy = false }
        }
    }
    fun open(id: String) {
        if (busy) return
        busy = true
        selected = true
        detail = null
        scope.launch {
            try {
                detailState.scrollToItem(0)
                detail = graph.browse.detail(id)
            }
            finally { busy = false }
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
                item { ApfAction(stringResource(Res.string.back), !busy, { selected = false }, primary = false) }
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
