package apf.spike

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch

@Composable
fun SpikeApp(onDiagnostics: (() -> Unit)? = null) {
    val client = remember { createPlatformClient() }
    val probe = remember(client) { ParkProbe(client) }
    val scope = rememberCoroutineScope()
    var about by remember { mutableStateOf(false) }
    var offlineDemo by remember { mutableStateOf(false) }
    var running by remember { mutableStateOf(false) }
    var result by remember { mutableStateOf<ProbeResult?>(null) }
    DisposableEffect(client) { onDispose { client.close() } }

    MaterialTheme {
        Surface(modifier = Modifier.fillMaxSize()) {
            Column(
                modifier = Modifier.safeDrawingPadding().verticalScroll(rememberScrollState()).padding(24.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Text("Amusement Parks Fun", style = MaterialTheme.typography.headlineMedium)
                Text("Prototype technique • ${platformName()}")
                if (offlineDemo) {
                    OfflineDemoScreen(onBack = { offlineDemo = false })
                } else if (about) {
                    Text("Ce prototype vérifie le code partagé et un appel public en lecture seule. IMP-006 ajoute des essais locaux séparés de carte, de stockage et de localisation à la demande. Aucun compte, suivi ou envoi GPS.")
                    OutlinedButton(onClick = { about = false }) { Text("Retour") }
                } else {
                    Text("Le Fleury", style = MaterialTheme.typography.titleLarge)
                    Text("Test de la connexion à l’API publique. Aucun appel n’est lancé automatiquement.")
                    Button(enabled = !running, onClick = {
                        if (!running) {
                            running = true
                            result = null
                            scope.launch {
                                try { result = probe.read() } finally { running = false }
                            }
                        }
                    }) { Text(if (running) "Connexion en cours…" else "Tester l’API") }
                    if (running) LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                    when (val current = result) {
                        is ProbeResult.Success -> {
                            Text(current.park.name, style = MaterialTheme.typography.titleLarge)
                            Text(listOfNotNull(current.park.city, current.park.countryCode).joinToString(" · "))
                            Text("Réponse API vérifiée")
                        }
                        is ProbeResult.HttpError -> Text("Serveur indisponible ou requête refusée (HTTP ${current.status}). Réessaie manuellement.")
                        ProbeResult.InvalidResponse -> Text("La réponse du serveur ne correspond pas au contrat attendu.")
                        ProbeResult.NetworkError -> Text("Connexion impossible. Vérifie le réseau puis réessaie.")
                        null -> Unit
                    }
                    Button(onClick = { offlineDemo = true }, enabled = !running) { Text("Carte et mode hors connexion") }
                    OutlinedButton(onClick = { about = true }, enabled = !running) { Text("À propos du prototype") }
                    if (onDiagnostics != null) {
                        OutlinedButton(onClick = onDiagnostics, enabled = !running) { Text("Diagnostic technique (Dev)") }
                    }
                }
            }
        }
    }
}
