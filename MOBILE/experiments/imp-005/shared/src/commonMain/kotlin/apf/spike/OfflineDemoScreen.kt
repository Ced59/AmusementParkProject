package apf.spike

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
internal expect fun rememberDemoInstaller(): OfflinePackInstaller?

@Composable
internal expect fun rememberInterruptedReplacementProbe(): (() -> Boolean)?

@Composable
internal expect fun PlatformMapSurface(pack: DemoPack, modifier: Modifier)

@Composable
internal expect fun PlatformLocationProbe()

@Composable
internal fun OfflineDemoScreen(onBack: () -> Unit) {
    val installer = rememberDemoInstaller()
    val interruptionProbe = rememberInterruptedReplacementProbe()
    val scope = rememberCoroutineScope()
    var pack by remember { mutableStateOf<DemoPack?>(null) }
    var busy by remember { mutableStateOf(true) }
    var status by remember { mutableStateOf("Lecture locale…") }
    var showMap by remember { mutableStateOf(true) }

    LaunchedEffect(installer) {
        try {
            pack = withContext(Dispatchers.Default) { installer?.readFixture() }
            status = when {
                installer == null -> "Stockage natif non intégré sur cette plateforme"
                pack != null -> "Pack local vérifié"
                else -> "Aucun pack local vérifié"
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            status = "Lecture du stockage impossible"
        } finally {
            busy = false
        }
    }

    fun install(corrupt: Boolean) {
        val activeInstaller = installer ?: return
        if (busy) return
        busy = true
        scope.launch {
            try {
                val (result, active) = withContext(Dispatchers.Default) {
                    val bytes = OfflineFixture.content.encodeToByteArray()
                    if (corrupt) bytes[0] = 0
                    val result = activeInstaller.install(bytes, OfflineFixture.trustedSha256)
                    result to activeInstaller.readFixture()
                }
                pack = active
                status = when (result) {
                    PackInstallResult.INSTALLED -> "Pack local installé et vérifié"
                    PackInstallResult.INVALID_CHECKSUM -> "Corruption refusée — pack précédent conservé si disponible"
                    PackInstallResult.INVALID_CONTENT -> "Format de pack refusé"
                    PackInstallResult.STORAGE_FAILURE -> "Échec du stockage — aucune installation confirmée"
                }
                if (result == PackInstallResult.INSTALLED && active == null) status = "Relecture de contrôle impossible"
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                status = "Échec de lecture ou d’installation"
            } finally {
                busy = false
            }
        }
    }

    Text("IMP-006 • Carte et mode hors connexion", style = MaterialTheme.typography.titleLarge)
    Text("Scène fictive, pas un plan du Fleury. Aucun téléchargement ni appel API sur cet écran.")
    Button(onClick = { install(false) }, enabled = !busy && installer != null) { Text("Installer le pack de test") }
    OutlinedButton(onClick = { install(true) }, enabled = !busy && pack != null) { Text("Simuler un pack corrompu") }
    if (interruptionProbe != null && installer != null) {
        OutlinedButton(enabled = !busy && pack != null, onClick = {
            busy = true
            scope.launch {
                try {
                    val (rolledBack, active) = withContext(Dispatchers.Default) {
                        interruptionProbe() to installer.readFixture()
                    }
                    pack = active
                    status = if (rolledBack && active != null) "Transaction interrompue — pack précédent vérifié"
                        else "Échec de la preuve de rollback"
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    status = "Échec du test de rollback"
                } finally {
                    busy = false
                }
            }
        }) { Text("Simuler une interruption SQLite") }
    }
    if (busy) LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
    Text(status)
    pack?.let { active ->
        Text("Révision ${active.revision} • ${active.points.size} points locaux")
        OutlinedButton(onClick = { showMap = !showMap }) {
            Text(if (showMap) "Masquer la carte" else "Afficher la carte")
        }
        if (showMap) PlatformMapSurface(active, Modifier.fillMaxWidth().height(300.dp))
        Text("Points de démonstration", style = MaterialTheme.typography.titleMedium)
        active.points.forEach { point -> Text(point.label) }
    }
    HorizontalDivider()
    Text("Position réelle — test indépendant de la scène fictive", style = MaterialTheme.typography.titleMedium)
    Text("La position reste en mémoire sur cet écran. Elle n’est pas envoyée ni enregistrée.")
    PlatformLocationProbe()
    OutlinedButton(onClick = onBack) { Text("Retour au test API") }
}
