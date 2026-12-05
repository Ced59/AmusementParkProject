package apf.spike

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Bundle
import android.os.Looper
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.coroutines.resume

@Composable
internal actual fun PlatformLocationProbe() {
    val context = LocalContext.current
    val owner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()
    var message by remember { mutableStateOf("Position non demandée") }
    var job by remember { mutableStateOf<Job?>(null) }
    var busy by remember { mutableStateOf(false) }
    var permissionPending by remember { mutableStateOf(false) }

    fun start() {
        if (busy || !owner.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) return
        busy = true
        message = "Recherche de position…"
        job = scope.launch {
            try {
                val fine = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
                val coarse = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
                if (!fine && !coarse) {
                    message = "Autorisation refusée"
                    return@launch
                }
                val manager = context.getSystemService(Context.LOCATION_SERVICE) as LocationManager
                val provider = when {
                    fine && manager.isProviderEnabled(LocationManager.GPS_PROVIDER) -> LocationManager.GPS_PROVIDER
                    manager.isProviderEnabled(LocationManager.NETWORK_PROVIDER) -> LocationManager.NETWORK_PROVIDER
                    else -> null
                }
                if (provider == null) {
                    message = "Aucun fournisseur de position utilisable"
                    return@launch
                }
                val location = withTimeoutOrNull(25_000) { awaitLocation(manager, provider) }
                message = if (location == null) "Aucune position reçue en 25 secondes"
                else "${location.latitude}, ${location.longitude} • précision ${if (location.hasAccuracy()) "${location.accuracy.toInt()} m" else "inconnue"} • ${if (fine) "autorisation précise" else "autorisation approximative"}"
            } catch (_: SecurityException) {
                message = "Autorisation de localisation retirée"
            } catch (_: IllegalArgumentException) {
                message = "Fournisseur de localisation indisponible"
            } finally {
                busy = false
            }
        }
    }

    val request = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { grants ->
        permissionPending = false
        if (grants.values.any { it }) start() else message = "Autorisation refusée"
    }

    DisposableEffect(owner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_STOP) {
                job?.cancel()
                message = "Position effacée — écran quitté"
            }
        }
        owner.lifecycle.addObserver(observer)
        onDispose {
            owner.lifecycle.removeObserver(observer)
            job?.cancel()
        }
    }

    Button(enabled = !busy && !permissionPending, onClick = {
        val permitted = listOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)
            .any { ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED }
        if (permitted) start() else {
            permissionPending = true
            request.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
        }
    }) { Text("Tester ma position") }
    Text(message)
}

@SuppressLint("MissingPermission")
private suspend fun awaitLocation(manager: LocationManager, provider: String): Location? =
    suspendCancellableCoroutine { continuation ->
        val listener = object : LocationListener {
            override fun onLocationChanged(location: Location) {
                manager.removeUpdates(this)
                if (continuation.isActive) continuation.resume(location)
            }
            override fun onProviderDisabled(provider: String) {
                manager.removeUpdates(this)
                if (continuation.isActive) continuation.resume(null)
            }
            override fun onProviderEnabled(provider: String) = Unit
            @Deprecated("Legacy provider callback")
            override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) = Unit
        }
        continuation.invokeOnCancellation { manager.removeUpdates(listener) }
        if (continuation.isActive) {
            manager.requestLocationUpdates(provider, 0L, 0f, listener, Looper.getMainLooper())
            if (!continuation.isActive) manager.removeUpdates(listener)
        }
    }
