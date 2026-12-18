package apf.mobile.presentation.features.downloads

import android.graphics.PointF
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import org.maplibre.android.MapLibre
import org.maplibre.android.camera.CameraPosition
import org.maplibre.android.camera.CameraUpdateFactory
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.geometry.LatLngBounds
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.android.maps.MapView
import org.maplibre.android.maps.Style
import kotlin.math.roundToInt

/** Android offline marker map (IMP-023) on MapLibre Native 13.0.2, the
 * version qualified by the IMP-005 spike, following its MapView lifecycle
 * pattern. The style is fully local (plain background + inline GeoJSON
 * markers from the verified pack): no tile, glyph, sprite or remote URL,
 * so rendering needs no network and no third-party geographic rights.
 * Marker names are native labels projected over the map, because style
 * text layers would require a glyph source. Pan, zoom and rotation are
 * the native gestures; tapping a marker opens its local sheet. */
@Composable
internal actual fun PilotOfflineMapSurface(
    markers: List<PilotMapMarker>,
    dark: Boolean,
    recenterRequests: Int,
    onMarkerSelected: (String) -> Unit,
    onUnavailable: () -> Unit,
    modifier: Modifier,
) {
    val context = LocalContext.current
    val owner = LocalLifecycleOwner.current
    val bounds = remember(markers) { PilotLocalMapState.bounds(markers) }
    val select by rememberUpdatedState(onMarkerSelected)
    val unavailable by rememberUpdatedState(onUnavailable)
    var map by remember(markers, dark) { mutableStateOf<MapLibreMap?>(null) }
    var cameraTick by remember(markers, dark) { mutableStateOf(0) }

    fun frame(nativeMap: MapLibreMap, animate: Boolean) {
        val target = bounds ?: return
        val update = if (target.isDegenerate) {
            CameraUpdateFactory.newLatLngZoom(
                LatLng(target.centerLatitude, target.centerLongitude), 17.0)
        } else {
            val box = LatLngBounds.Builder()
                .include(LatLng(target.minLatitude, target.minLongitude))
                .include(LatLng(target.maxLatitude, target.maxLongitude))
                .build()
            CameraUpdateFactory.newLatLngBounds(box, 96)
        }
        if (animate) nativeMap.animateCamera(update) else nativeMap.moveCamera(update)
    }

    val view = remember(context, markers, dark) {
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
        val failListener = MapView.OnDidFailLoadingMapListener {
            if (!destroyed) unavailable()
        }
        view.addOnDidFailLoadingMapListener(failListener)
        val observer = LifecycleEventObserver { _, event ->
            if (!destroyed) when (event) {
                Lifecycle.Event.ON_START -> if (!started) { view.onStart(); started = true }
                Lifecycle.Event.ON_RESUME -> if (!resumed) { view.onResume(); resumed = true }
                Lifecycle.Event.ON_PAUSE -> pause()
                Lifecycle.Event.ON_STOP -> stop()
                Lifecycle.Event.ON_DESTROY -> destroy()
                else -> Unit
            }
        }
        owner.lifecycle.addObserver(observer)
        view.getMapAsync { nativeMap ->
            if (!destroyed) {
                nativeMap.uiSettings.isAttributionEnabled = false
                nativeMap.uiSettings.isCompassEnabled = true
                nativeMap.uiSettings.isRotateGesturesEnabled = true
                nativeMap.uiSettings.isZoomGesturesEnabled = true
                nativeMap.uiSettings.isScrollGesturesEnabled = true
                bounds?.let {
                    nativeMap.cameraPosition = CameraPosition.Builder()
                        .target(LatLng(it.centerLatitude, it.centerLongitude))
                        .zoom(16.0)
                        .build()
                }
                nativeMap.addOnCameraMoveListener { if (!destroyed) cameraTick++ }
                nativeMap.addOnCameraIdleListener { if (!destroyed) cameraTick++ }
                nativeMap.addOnMapClickListener { tapped ->
                    val screen = nativeMap.projection.toScreenLocation(tapped)
                    val hit = nativeMap.queryRenderedFeatures(
                        PointF(screen.x, screen.y), PILOT_MAP_CIRCLE_LAYER)
                        .firstOrNull()?.getStringProperty("itemId")
                    if (hit != null) select(hit)
                    hit != null
                }
                nativeMap.setStyle(Style.Builder().fromJson(pilotLocalMapStyle(markers, dark))) {
                    if (!destroyed) view.post { if (!destroyed) frame(nativeMap, animate = false) }
                }
                map = nativeMap
            }
        }
        onDispose {
            owner.lifecycle.removeObserver(observer)
            if (!destroyed) view.removeOnDidFailLoadingMapListener(failListener)
            destroy()
        }
    }

    LaunchedEffect(recenterRequests) {
        if (recenterRequests > 0) map?.let { frame(it, animate = true) }
    }

    // Clip projected labels to the map surface at the edges.
    Box(modifier.clipToBounds()) {
        key(view) { AndroidView(factory = { view }, modifier = Modifier.matchParentSize()) }
        // Native name labels, reprojected on every camera move. They carry
        // no click handler, so gestures and marker taps reach the map.
        val nativeMap = map
        if (nativeMap != null) {
            val density = LocalDensity.current
            val labelBackground = if (dark) Color(0xCC151A17) else Color(0xCCFFFFFF)
            val labelColor = if (dark) Color(0xFFF5F5EC) else Color(0xFF19201D)
            // Read the tick so labels follow pan/zoom/rotation.
            @Suppress("UNUSED_EXPRESSION") cameraTick
            markers.forEach { marker ->
                val point = nativeMap.projection.toScreenLocation(
                    LatLng(marker.latitude, marker.longitude))
                if (point.x >= 0 && point.y >= 0 &&
                    point.x <= view.width && point.y <= view.height) {
                    Text(
                        marker.name,
                        color = labelColor,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        modifier = Modifier
                            .offset {
                                IntOffset(
                                    point.x.roundToInt() + with(density) { 12.dp.roundToPx() },
                                    point.y.roundToInt() - with(density) { 8.dp.roundToPx() },
                                )
                            }
                            .background(labelBackground)
                            .padding(horizontal = 4.dp, vertical = 1.dp),
                    )
                }
            }
        }
    }
}
