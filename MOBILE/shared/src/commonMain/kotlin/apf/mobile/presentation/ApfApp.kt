package apf.mobile.presentation

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import apf.mobile.application.CatalogResult
import apf.mobile.application.Environment
import apf.mobile.domain.ParkPage
import apf.mobile.domain.ParkDetail
import kotlinx.coroutines.launch

@Composable
fun ApfApp(environmentName: String) {
    val environment = remember(environmentName) { Environment.fromName(environmentName) }
    val graph = remember(environment) { AppGraph(environment) }
    DisposableEffect(graph) { onDispose { graph.close() } }
    ApfTheme { ApfScaffold { CatalogScreen(graph, environment) } }
}

@Composable
private fun CatalogScreen(graph: AppGraph, environment: Environment) {
    val scope = rememberCoroutineScope()
    var query by remember { mutableStateOf("") }
    var submitted by remember { mutableStateOf("") }
    var result by remember { mutableStateOf<CatalogResult<ParkPage>?>(null) }
    var detail by remember { mutableStateOf<CatalogResult<ParkDetail>?>(null) }
    var selected by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    fun load(text: String, page: Int) {
        if (busy) return
        busy = true
        submitted = text.trim()
        selected = false
        detail = null
        scope.launch {
            try { result = graph.browse.search(text, page) }
            finally { busy = false }
        }
    }
    fun open(id: String) {
        if (busy) return
        busy = true
        selected = true
        detail = null
        scope.launch {
            try { detail = graph.browse.detail(id) }
            finally { busy = false }
        }
    }
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item { ApfHeading("Amusement Parks Fun", major = true) }
        if (environment != Environment.PRODUCTION) item {
            Text("APF " + environment.label + " · 0.1.2", style = MaterialTheme.typography.labelMedium, color = apfColors.muted)
        }
        if (selected) {
            item { ApfAction("Retour aux parcs", !busy, { selected = false }, primary = false) }
            if (busy) item { LinearProgressIndicator(Modifier.fillMaxWidth()) }
            when (val item = detail) {
                is CatalogResult.Data -> {
                    val park = item.value
                    item { ApfHeading(park.park.name, major = true) }
                    if (park.park.location.isNotBlank()) item { Text(park.park.location, color = apfColors.muted) }
                    item {
                        ApfPanel {
                            ApfHeading("À découvrir")
                            park.attractions?.let { Text("Attractions : $it") }
                            park.shows?.let { Text("Spectacles : $it") }
                            park.restaurants?.let { Text("Restaurants : $it") }
                            park.shops?.let { Text("Boutiques : $it") }
                            if (listOf(park.attractions, park.shows, park.restaurants, park.shops).all { it == null })
                                ApfStatus("Les statistiques ne sont pas disponibles.")
                        }
                    }
                    item { Text("Source : catalogue public Amusement Parks Fun", style = MaterialTheme.typography.labelMedium, color = apfColors.muted) }
                }
                null -> Unit
                else -> item { ApfStatus(message(item), error = true) }
            }
        } else {
            item { ApfHeading("Explorer les parcs") }
            item { ApfField(query, { query = it.take(80) }, "Nom du parc", !busy) }
            item {
                ApfAction(if (query.isBlank()) "Afficher les parcs" else "Rechercher",
                    !busy && environment.baseUrl != null, { load(query, 1) }, modifier = Modifier.fillMaxWidth())
            }
            if (environment.baseUrl == null) item { ApfStatus("Aucun serveur de staging configuré.") }
            if (busy) item { LinearProgressIndicator(Modifier.fillMaxWidth()) }
            when (val current = result) {
                is CatalogResult.Data -> {
                    val page = current.value
                    if (page.parks.isEmpty()) item { ApfStatus("Aucun parc trouvé.") }
                    else {
                        item { ApfStatus("Page " + page.page + (page.totalPages?.let { " / $it" } ?: "")) }
                        items(page.parks, key = { "park:" + it.id }) { park ->
                            ApfListEntry(park.name, park.location, !busy) { open(park.id) }
                        }
                    }
                    item {
                        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            ApfAction("Précédent", !busy && page.page > 1, { load(submitted, page.page - 1) },
                                primary = false, modifier = Modifier.fillMaxWidth())
                            ApfAction("Suivant", !busy && page.page < 100000 &&
                                (page.totalPages?.let { page.page < it } ?: (page.parks.size == 20)),
                                { load(submitted, page.page + 1) }, primary = false, modifier = Modifier.fillMaxWidth())
                        }
                    }
                }
                null -> item { ApfStatus("Consulte le catalogue réel. Aucun compte ni localisation nécessaires.") }
                else -> item { ApfStatus(message(current), error = true) }
            }
        }
    }
}
private fun message(result: CatalogResult<*>): String = when (result) {
    is CatalogResult.HttpError -> "Le serveur ne répond pas normalement (HTTP " + result.status + "). Réessaie."
    CatalogResult.NetworkError -> "Connexion impossible. Vérifie ton réseau puis réessaie."
    CatalogResult.InvalidResponse -> "Les données reçues ne sont pas exploitables. Réessaie plus tard."
    CatalogResult.Unconfigured -> "Aucun serveur configuré."
    is CatalogResult.Data -> ""
}
