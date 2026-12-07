package apf.mobile.presentation

import androidx.compose.foundation.isSystemInDarkTheme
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
    MaterialTheme(colorScheme = if (isSystemInDarkTheme()) darkColorScheme() else lightColorScheme()) {
        Surface(modifier = Modifier.fillMaxSize()) { CatalogScreen(graph, environment) }
    }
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
    Column(Modifier.fillMaxSize().safeDrawingPadding().padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("Amusement Parks Fun", style = MaterialTheme.typography.headlineSmall)
        if (environment != Environment.PRODUCTION) Text("APF " + environment.label + " · 0.1", style = MaterialTheme.typography.labelMedium)
        if (selected) {
            OutlinedButton(onClick = { selected = false }, enabled = !busy) { Text("Retour aux parcs") }
            if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
            when (val item = detail) {
                is CatalogResult.Data -> {
                    val park = item.value
                    LazyColumn(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        item { Text(park.park.name, style = MaterialTheme.typography.headlineMedium) }
                        item { if (park.park.location.isNotBlank()) Text(park.park.location) }
                        item {
                            Text("À découvrir", style = MaterialTheme.typography.titleLarge)
                            park.attractions?.let { Text("Attractions : $it") }
                            park.shows?.let { Text("Spectacles : $it") }
                            park.restaurants?.let { Text("Restaurants : $it") }
                            park.shops?.let { Text("Boutiques : $it") }
                            if (listOf(park.attractions, park.shows, park.restaurants, park.shops).all { it == null })
                                Text("Les statistiques ne sont pas disponibles.")
                        }
                        item { Text("Source : catalogue public Amusement Parks Fun", style = MaterialTheme.typography.labelMedium) }
                    }
                }
                null -> Unit
                else -> Text(message(item))
            }
        } else {
            Text("Explorer les parcs", style = MaterialTheme.typography.titleLarge)
            OutlinedTextField(value = query, onValueChange = { query = it.take(80) }, modifier = Modifier.fillMaxWidth(),
                label = { Text("Nom du parc") }, singleLine = true, enabled = !busy)
            Button(onClick = { load(query, 1) }, enabled = !busy && environment.baseUrl != null, modifier = Modifier.fillMaxWidth()) {
                Text(if (query.isBlank()) "Afficher les parcs" else "Rechercher")
            }
            if (environment.baseUrl == null) Text("Aucun serveur de staging configuré.")
            if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
            when (val current = result) {
                is CatalogResult.Data -> {
                    val page = current.value
                    if (page.parks.isEmpty()) Text("Aucun parc trouvé.")
                    else {
                        Text("Page " + page.page + (page.totalPages?.let { " / $it" } ?: ""))
                        LazyColumn(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(page.parks, key = { it.id }) { park ->
                                OutlinedCard(onClick = { open(park.id) }, enabled = !busy, modifier = Modifier.fillMaxWidth()) {
                                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                        Text(park.name, style = MaterialTheme.typography.titleMedium)
                                        if (park.location.isNotBlank()) Text(park.location)
                                    }
                                }
                            }
                        }
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        OutlinedButton(onClick = { load(submitted, page.page - 1) }, enabled = !busy && page.page > 1) { Text("Précédent") }
                        OutlinedButton(onClick = { load(submitted, page.page + 1) }, enabled = !busy && page.page < 100000 &&
                            (page.totalPages?.let { page.page < it } ?: (page.parks.size == 20))) { Text("Suivant") }
                    }
                }
                null -> Text("Consulte le catalogue réel. Aucun compte ni localisation nécessaires.")
                else -> Text(message(current))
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
