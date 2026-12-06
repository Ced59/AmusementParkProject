package apf.spike

import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.os.BatteryManager
import android.os.Build
import android.os.Debug
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.FrameMetrics
import android.view.Window
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import java.io.File
import java.util.UUID

private const val SAMPLE_COUNT = 20
private const val MAP_SAMPLE_MS = 12_000L
private const val MAX_FRAMES = 2400

private data class LocalResults(
    val installUs: List<Long>,
    val readUs: List<Long>,
    val corruptionRejected: Boolean,
    val rollbackVerified: Boolean,
    val pssKiB: Int,
    val fixtureBytes: Int
)

private data class MapResults(
    val styleReadyMs: Long?,
    val frameUs: List<Long>,
    val droppedCallbacks: Int,
    val capped: Boolean
)

private fun microsSince(start: Long): Long =
    (SystemClock.elapsedRealtimeNanos() - start).coerceAtLeast(0) / 1_000

private fun sampleBattery(context: Context): Int? =
    (context.getSystemService(Context.BATTERY_SERVICE) as? BatteryManager)
        ?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)?.takeIf { it in 0..100 }

private fun collectLocal(context: Context): LocalResults {
    // Separate disposable database; never write, erase or roll back the existing IMP-006 pack.
    val name = "imp007-diagnostic-" + UUID.randomUUID().toString() + ".db"
    val bytes = OfflineFixture.content.encodeToByteArray()
    val install = mutableListOf<Long>()
    val read = mutableListOf<Long>()
    try {
        AndroidOfflinePackStore(context, name).use { store ->
            val installer = OfflinePackInstaller(AndroidPackDigest, store)
            repeat(SAMPLE_COUNT) {
                var start = SystemClock.elapsedRealtimeNanos()
                val status = installer.install(bytes, OfflineFixture.trustedSha256)
                install += microsSince(start)
                check(status == PackInstallResult.INSTALLED)
                start = SystemClock.elapsedRealtimeNanos()
                val active = installer.readFixture()
                read += microsSince(start)
                check(active != null && active.points.size == 2 && active.revision == 1)
            }
            val corrupt = bytes.copyOf().apply { this[0] = 0 }
            val rejected = installer.install(corrupt, OfflineFixture.trustedSha256) ==
                PackInstallResult.INVALID_CHECKSUM && store.read()?.contentEquals(bytes) == true
            val rolledBack = store.simulateInterruptedReplacement() &&
                store.read()?.contentEquals(bytes) == true && installer.readFixture() != null
            val memory = Debug.MemoryInfo().also { Debug.getMemoryInfo(it) }
            return LocalResults(install.toList(), read.toList(), rejected, rolledBack, memory.totalPss, bytes.size)
        }
    } finally {
        context.deleteDatabase(name)
    }
}

@Suppress("DEPRECATION")
private fun deviceSummary(context: Context): String {
    val info = context.packageManager.getPackageInfo(context.packageName, 0)
    val versionCode = if (Build.VERSION.SDK_INT >= 28) info.longVersionCode else info.versionCode.toLong()
    val files = listOf(context.applicationInfo.sourceDir) + context.applicationInfo.splitSourceDirs.orEmpty()
    val apkBytes = files.sumOf { File(it).length() }
    val ram = ActivityManager.MemoryInfo().also {
        (context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager).getMemoryInfo(it)
    }
    return listOf(
        "Version : " + info.versionName + " / " + versionCode,
        "Canal : " + context.packageName,
        "Appareil : " + Build.MANUFACTURER + " " + Build.MODEL,
        "Android : " + Build.VERSION.RELEASE + " (SDK " + Build.VERSION.SDK_INT + ")",
        "RAM totale MiB : " + ram.totalMem / (1024 * 1024),
        "Fichiers APK installés (octets, hors données) : " + apkBytes
    ).joinToString("\n")
}

private fun formatSamples(label: String, values: List<Long>): String =
    if (values.isEmpty()) "$label : non mesuré"
    else "$label : n=" + values.size + "; p50=" + nearestRank(values, 0.50) +
        " µs; p95=" + nearestRank(values, 0.95) + " µs\nValeurs µs : " + values.joinToString(",")

private fun report(
    device: String, startupProxyMs: Long?, local: LocalResults?, map: MapResults?,
    batteryStart: Int?, batteryEnd: Int?, localError: Boolean, mapInterrupted: Boolean
): String = buildString {
    appendLine("APF Dev — IMP-007 / rapport local v1")
    appendLine(device)
    appendLine("Activity.onCreate → premier callback de frame Compose (proxy, pas TTID/TTFD ni cold start garanti) : " +
        (startupProxyMs?.let { "$it ms" } ?: "non mesuré"))
    appendLine("Batterie début/fin (%) : " + (batteryStart ?: "N/A") + " / " + (batteryEnd ?: "N/A") +
        " ; instantanés, pas une mesure d'autonomie")
    if (local == null) appendLine(if (localError) "Tests locaux : échec" else "Tests locaux : non exécutés")
    else {
        appendLine("Fixture fictive (octets) : " + local.fixtureBytes)
        appendLine(formatSamples("Installation SQLite + validation", local.installUs))
        appendLine(formatSamples("Lecture SQLite + validation", local.readUs))
        appendLine("Corruption refusée / fixture conservée : " + local.corruptionRejected)
        appendLine("Rollback SQLite simulé / fixture conservée : " + local.rollbackVerified)
        appendLine("PSS processus après tests (KiB) : " + local.pssKiB)
    }
    if (map == null) appendLine(if (mapInterrupted) "Carte : session interrompue, pas de mesure retenue" else "Carte : non mesurée")
    else {
        appendLine("Style MapLibre prêt (ms depuis ouverture) : " + (map.styleReadyMs ?: "non confirmé"))
        appendLine(formatSamples("Frames fenêtre Android pendant carte (pas FPS GPU MapLibre)", map.frameUs))
        appendLine("Callbacks perdus : " + map.droppedCallbacks + "; plafond échantillons atteint : " + map.capped)
    }
    appendLine("Non mesurés : TTID/TTFD réels, énergie 4h, trafic, GPS refus/révocation, mémoire 20 ouvertures carte, FPS GPU, VPS, droits.")
    appendLine("Aucune coordonnée GPS, identifiant matériel unique, jeton, log brut ou donnée de visite. Aucun envoi automatique.")
}

@Composable
fun AndroidDiagnosticsScreen(window: Window, startupProxyMs: Long?, onBack: () -> Unit) {
    val context = LocalContext.current
    if (!isDevDiagnosticsPackage(context.packageName)) return
    val app = context.applicationContext
    val owner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()
    val device = remember(app) { deviceSummary(app) }
    val batteryStart = remember(app) { sampleBattery(app) }
    var batteryEnd by remember { mutableStateOf(batteryStart) }
    var local by remember { mutableStateOf<LocalResults?>(null) }
    var localError by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var mapVisible by remember { mutableStateOf(false) }
    var mapResult by remember { mutableStateOf<MapResults?>(null) }
    var mapInterrupted by remember { mutableStateOf(false) }
    var mapStart by remember { mutableLongStateOf(0L) }
    var styleMs by remember { mutableStateOf<Long?>(null) }
    val frames = remember { mutableListOf<Long>() }
    val dropped = remember { intArrayOf(0) }
    val capped = remember { booleanArrayOf(false) }
    val fixture = remember { Json.decodeFromString<DemoPack>(OfflineFixture.content) }

    DisposableEffect(owner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_STOP && mapVisible) {
                mapInterrupted = true
                mapResult = null
                mapVisible = false
            }
        }
        owner.lifecycle.addObserver(observer)
        onDispose { owner.lifecycle.removeObserver(observer) }
    }
    if (mapVisible) {
        DisposableEffect(window) {
            val listener = Window.OnFrameMetricsAvailableListener { _, metrics, lost ->
                val nanos = metrics.getMetric(FrameMetrics.TOTAL_DURATION)
                if (mapVisible) {
                    dropped[0] += lost
                    if (nanos >= 0 && frames.size < MAX_FRAMES) frames.add(nanos / 1_000)
                    else if (frames.size >= MAX_FRAMES) capped[0] = true
                }
            }
            window.addOnFrameMetricsAvailableListener(listener, Handler(Looper.getMainLooper()))
            onDispose { window.removeOnFrameMetricsAvailableListener(listener) }
        }
        LaunchedEffect(Unit) {
            delay(MAP_SAMPLE_MS)
            mapResult = MapResults(styleMs, frames.toList(), dropped[0], capped[0])
            batteryEnd = sampleBattery(app)
            mapVisible = false
        }
    }
    MaterialTheme {
        Surface(modifier = Modifier.fillMaxSize()) {
            Column(
                modifier = Modifier.safeDrawingPadding().verticalScroll(rememberScrollState()).padding(24.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text("Diagnostic technique • Dev", style = MaterialTheme.typography.headlineSmall)
                Text("Mesures locales volontaires. Aucun accès GPS, appel API ou envoi automatique. Le pack de visite existant n'est pas modifié.")
                Text(device)
                Text("Premier callback Compose : " + (startupProxyMs?.let { "$it ms" } ?: "non mesuré") +
                    " (indicateur, pas TTFD)")
                Button(enabled = !busy && !mapVisible, onClick = {
                    busy = true
                    local = null
                    localError = false
                    scope.launch {
                        try {
                            local = withContext(Dispatchers.IO) { collectLocal(app) }
                            batteryEnd = sampleBattery(app)
                        } catch (e: CancellationException) {
                            throw e
                        } catch (_: Exception) {
                            localError = true
                        } finally {
                            busy = false
                        }
                    }
                }) { Text("Lancer les tests locaux (20 répétitions)") }
                if (busy) LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                if (localError) Text("Échec des tests locaux. Aucun résultat de performance validé.")
                local?.let {
                    Text("Installation p50/p95 : " + nearestRank(it.installUs, .5) + " / " + nearestRank(it.installUs, .95) + " µs")
                    Text("Lecture p50/p95 : " + nearestRank(it.readUs, .5) + " / " + nearestRank(it.readUs, .95) + " µs")
                    Text("Corruption : " + (if (it.corruptionRejected) "refusée" else "ÉCHEC"))
                    Text("Rollback simulé : " + (if (it.rollbackVerified) "vérifié" else "ÉCHEC"))
                    Text("PSS processus : " + it.pssKiB + " KiB")
                }
                Button(enabled = !busy && !mapVisible, onClick = {
                    frames.clear()
                    dropped[0] = 0
                    capped[0] = false
                    styleMs = null
                    mapResult = null
                    mapInterrupted = false
                    mapStart = SystemClock.elapsedRealtimeNanos()
                    mapVisible = true
                }) { Text("Mesurer la carte (12 secondes)") }
                if (mapVisible) {
                    Text("Déplace et zoome la carte pendant 12 secondes.")
                    CompositionLocalProvider(LocalMapStyleReady provides {
                        if (mapVisible && styleMs == null) styleMs = microsSince(mapStart) / 1000
                    }) {
                        PlatformMapSurface(fixture, Modifier.fillMaxWidth().height(300.dp))
                    }
                }
                if (mapInterrupted) Text("Mesure interrompue. Relance le test si nécessaire.")
                mapResult?.let {
                    Text("Style prêt : " + (it.styleReadyMs?.let { ms -> "$ms ms" } ?: "non confirmé"))
                    Text("Frames de la fenêtre : " + it.frameUs.size + " ; p95 " +
                        (nearestRank(it.frameUs, .95)?.let { us -> "$us µs" } ?: "non mesuré"))
                    Text("Ce n'est pas une mesure des FPS GPU MapLibre.")
                }
                Text("Batterie : " + (batteryEnd?.let { "$it %" } ?: "non disponible") + " (instantané)")
                OutlinedButton(enabled = !busy && !mapVisible, onClick = {
                    val body = report(device, startupProxyMs, local, mapResult, batteryStart,
                        sampleBattery(app), localError, mapInterrupted)
                    val share = Intent(Intent.ACTION_SEND).apply {
                        type = "text/plain"
                        putExtra(Intent.EXTRA_TEXT, body)
                    }
                    context.startActivity(Intent.createChooser(share, "Partager le rapport local"))
                }) { Text("Exporter / partager le rapport") }
                OutlinedButton(enabled = !busy, onClick = onBack) { Text("Retour") }
            }
        }
    }
}
