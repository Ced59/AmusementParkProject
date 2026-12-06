package apf.spike

import androidx.compose.foundation.layout.Column
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import org.maplibre.android.MapLibre
import org.maplibre.android.camera.CameraPosition
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.android.maps.MapView
import org.maplibre.android.maps.Style

internal val LocalMapStyleReady = staticCompositionLocalOf<(() -> Unit)?> { null }

@Composable
internal actual fun PlatformMapSurface(pack: DemoPack, modifier: Modifier) {
    val context = LocalContext.current
    val styleReady by rememberUpdatedState(LocalMapStyleReady.current)
    val owner = LocalLifecycleOwner.current
    val center = remember(pack) {
        CameraPosition.Builder().target(LatLng(
            pack.points.map { it.latitude }.average(),
            pack.points.map { it.longitude }.average()
        )).zoom(16.0).build()
    }
    var failed by remember(pack) { mutableStateOf(false) }
    var map by remember(pack) { mutableStateOf<MapLibreMap?>(null) }
    if (failed) {
        Text("Carte native indisponible. La liste locale reste accessible.")
        return
    }
    val view = remember(context, pack) {
        MapLibre.getInstance(context.applicationContext)
        MapView(context).also { it.onCreate(null) }
    }

    DisposableEffect(view, owner) {
        var destroyed = false
        var started = false
        var resumed = false
        fun pause() {
            if (resumed) {
                view.onPause()
                resumed = false
            }
        }
        fun stop() {
            pause()
            if (started) {
                view.onStop()
                started = false
            }
        }
        fun destroy() {
            if (!destroyed) {
                stop()
                destroyed = true
                map = null
                view.onDestroy()
            }
        }
        val listener = MapView.OnDidFailLoadingMapListener { if (!destroyed) failed = true }
        view.addOnDidFailLoadingMapListener(listener)
        val observer = LifecycleEventObserver { _, event ->
            if (!destroyed) when (event) {
                Lifecycle.Event.ON_START -> {
                    if (!started) { view.onStart(); started = true }
                }
                Lifecycle.Event.ON_RESUME -> {
                    if (!resumed) { view.onResume(); resumed = true }
                }
                Lifecycle.Event.ON_PAUSE -> pause()
                Lifecycle.Event.ON_STOP -> stop()
                Lifecycle.Event.ON_DESTROY -> destroy()
                else -> Unit
            }
        }
        owner.lifecycle.addObserver(observer)
        view.getMapAsync { nativeMap ->
            if (!destroyed) {
                nativeMap.cameraPosition = center
                nativeMap.setStyle(Style.Builder().fromJson(demoMapStyle(pack))) {
                    if (!destroyed) styleReady?.invoke()
                }
                map = nativeMap
            }
        }
        onDispose {
            owner.lifecycle.removeObserver(observer)
            if (!destroyed) view.removeOnDidFailLoadingMapListener(listener)
            destroy()
        }
    }

    Column {
        key(view) { AndroidView(factory = { view }, modifier = modifier) }
        OutlinedButton(onClick = { map?.cameraPosition = center }, enabled = map != null) {
            Text("Recentrer la scène")
        }
    }
}
