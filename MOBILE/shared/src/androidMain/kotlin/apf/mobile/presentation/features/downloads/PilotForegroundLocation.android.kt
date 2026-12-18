package apf.mobile.presentation.features.downloads

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Build
import android.os.Bundle
import android.os.Looper
import android.view.Surface
import android.view.WindowManager
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Android foreground location adapter (IMP-024), injected into the map
 * surface and driven by [PilotLocationStateHolder]: platform
 * [LocationManager] only (no extra SDK, no Google services), permission
 * checked here but requested by the surface solely on the explicit
 * "locate me" tap, updates at a bounded rate only while the map is
 * visible and the app is in the foreground, position kept in memory —
 * never stored, never sent, no background location. The compass heading
 * is exposed only while the rotation sensor reports reliable accuracy. */
@SuppressLint("MissingPermission")
internal class PilotForegroundLocation(
    private val context: Context,
    private val holder: PilotLocationStateHolder,
    private val onCenterOnFix: (latitude: Double, longitude: Double) -> Unit,
) {
    var headingDegrees by mutableStateOf<Double?>(null)
        private set
    var headingReliable by mutableStateOf(false)
        private set

    private val locationManager =
        context.getSystemService(Context.LOCATION_SERVICE) as LocationManager
    private val sensorManager =
        context.getSystemService(Context.SENSOR_SERVICE) as SensorManager
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var listening = false
    private var centerOnNextFix = false
    private var noFixJob: Job? = null

    private val locationListener = object : LocationListener {
        override fun onLocationChanged(location: Location) {
            val accuracy = if (location.hasAccuracy()) location.accuracy.toDouble() else null
            if (!PilotLocalLocationState.isUsable(
                    location.latitude, location.longitude, accuracy)) return
            noFixJob?.cancel()
            holder.onFix(
                PilotUserPosition(
                    location.latitude, location.longitude, accuracy,
                    approximate = !fineGranted(),
                ),
            )
            if (centerOnNextFix) {
                centerOnNextFix = false
                onCenterOnFix(location.latitude, location.longitude)
            }
        }

        override fun onProviderDisabled(provider: String) {
            if (holder.desired && enabledProviders().isEmpty()) holder.onProviderOff()
        }

        override fun onProviderEnabled(provider: String) = Unit

        @Deprecated("Legacy provider callback")
        override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) = Unit
    }

    private val headingListener = object : SensorEventListener {
        override fun onSensorChanged(event: SensorEvent) {
            if (event.sensor.type != Sensor.TYPE_ROTATION_VECTOR) return
            val matrix = FloatArray(9)
            SensorManager.getRotationMatrixFromVector(matrix, event.values)
            // Sensor axes are physical and do not rotate with the
            // display: remap to the current display rotation so the
            // azimuth is relative to the top of the screen in
            // landscape as well as portrait.
            val remapped = FloatArray(9)
            val (axisX, axisY) = when (displayRotation()) {
                Surface.ROTATION_90 ->
                    SensorManager.AXIS_Y to SensorManager.AXIS_MINUS_X
                Surface.ROTATION_180 ->
                    SensorManager.AXIS_MINUS_X to SensorManager.AXIS_MINUS_Y
                Surface.ROTATION_270 ->
                    SensorManager.AXIS_MINUS_Y to SensorManager.AXIS_X
                else -> SensorManager.AXIS_X to SensorManager.AXIS_Y
            }
            SensorManager.remapCoordinateSystem(matrix, axisX, axisY, remapped)
            val orientation = FloatArray(3)
            SensorManager.getOrientation(remapped, orientation)
            headingDegrees = (Math.toDegrees(orientation[0].toDouble()) + 360.0) % 360.0
        }

        override fun onAccuracyChanged(sensor: Sensor, accuracy: Int) {
            headingReliable = accuracy >= SensorManager.SENSOR_STATUS_ACCURACY_MEDIUM
        }
    }

    fun fineGranted(): Boolean =
        context.checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) ==
            PackageManager.PERMISSION_GRANTED

    fun coarseGranted(): Boolean =
        context.checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION) ==
            PackageManager.PERMISSION_GRANTED

    fun hasPermission(): Boolean = fineGranted() || coarseGranted()

    /** Explicit locate tap: centre on the coming fix, start now when the
     * permission is already granted, otherwise ask the surface to launch
     * the permission request (the only place it is ever asked). */
    fun requestLocate(onNeedPermission: () -> Unit) {
        centerOnNextFix = true
        if (hasPermission()) start() else onNeedPermission()
    }

    fun onPermissionResult(grants: Map<String, Boolean>) {
        if (grants.values.any { it }) start() else holder.onDenied()
    }

    /** Start or resume tracking. Any previous position is invalidated
     * first, so a stale fix is never presented as current. Permission is
     * checked at the top; the suppression covers the provider calls. */
    @SuppressLint("MissingPermission")
    fun start() {
        if (!hasPermission()) {
            // Permission revoked (or never granted): stop honestly.
            stop()
            holder.onDenied()
            return
        }
        val providers = enabledProviders()
        if (providers.isEmpty()) {
            holder.onProviderOff()
            return
        }
        // Already tracking (for example the lifecycle observer replayed
        // on a theme-change MapView recreation): keep the live fix and
        // subscriptions instead of restarting the search.
        if (listening) return
        stop()
        holder.beginSearch()
        try {
            providers.forEach { provider ->
                locationManager.requestLocationUpdates(
                    provider, 2_000L, 3f, locationListener, Looper.getMainLooper())
            }
        } catch (_: SecurityException) {
            holder.onDenied()
            return
        } catch (_: IllegalArgumentException) {
            holder.onProviderOff()
            return
        }
        listening = true
        sensorManager.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR)?.let { sensor ->
            sensorManager.registerListener(
                headingListener, sensor, SensorManager.SENSOR_DELAY_UI)
        }
        // No fix within a bounded wait is stated, while updates keep
        // running for as long as the map stays visible in the foreground.
        noFixJob = scope.launch {
            delay(25_000)
            if (holder.desired &&
                holder.state.status == PilotLocationStatus.Locating) {
                holder.onNoFix()
            }
        }
    }

    /** Stop updates and sensors (user stop, map hidden, app backgrounded
     * or surface disposed). Intent and state belong to the holder. */
    fun stop() {
        noFixJob?.cancel()
        noFixJob = null
        if (listening) {
            listening = false
            runCatching { locationManager.removeUpdates(locationListener) }
            runCatching { sensorManager.unregisterListener(headingListener) }
        }
    }

    @Suppress("DEPRECATION")
    private fun displayRotation(): Int =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            context.display?.rotation ?: Surface.ROTATION_0
        } else {
            (context.getSystemService(Context.WINDOW_SERVICE) as WindowManager)
                .defaultDisplay.rotation
        }

    private fun enabledProviders(): List<String> = listOf(
        LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER,
    ).filter { runCatching { locationManager.isProviderEnabled(it) }.getOrDefault(false) }
}
