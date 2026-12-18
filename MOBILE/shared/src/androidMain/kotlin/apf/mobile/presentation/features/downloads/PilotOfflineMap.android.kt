package apf.mobile.presentation.features.downloads

import android.Manifest
import android.view.MotionEvent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.Alignment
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
import androidx.compose.ui.draw.rotate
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
 * the native gestures; tapping a marker opens its local sheet.
 *
 * IMP-024 foreground GPS: the platform LocationManager only (no extra
 * SDK, no Google services), permission requested solely on the explicit
 * "locate me" tap, updates at a bounded rate only while this surface is
 * composed and the app is in the foreground, and the position kept in
 * memory — never stored, never sent, no background location. The user
 * dot carries its accuracy radius; the compass heading is shown only
 * while the rotation sensor reports a reliable accuracy. */
@Composable
internal actual fun PilotOfflineMapSurface(
    markers: List<PilotMapMarker>,
    dark: Boolean,
    recenterRequests: Int,
    locationHolder: PilotLocationStateHolder,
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
    var tappedId by remember(markers, dark) { mutableStateOf<String?>(null) }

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
            CameraUpdateFactory.newLatLngBounds(box, 56)
        }
        if (animate) nativeMap.animateCamera(update) else nativeMap.moveCamera(update)
    }

    // --- IMP-024 foreground location: holder owns intent and state,
    // the injected Android adapter owns providers and sensors. The
    // composable only binds lifecycle and the permission launcher.
    val mapRef = remember { mutableStateOf<MapLibreMap?>(null) }
    val location = remember(context, locationHolder) {
        PilotForegroundLocation(context, locationHolder) { latitude, longitude ->
            mapRef.value?.let { nativeMap ->
                val zoom = maxOf(nativeMap.cameraPosition.zoom, 17.0)
                nativeMap.animateCamera(
                    CameraUpdateFactory.newLatLngZoom(LatLng(latitude, longitude), zoom))
            }
        }
    }
    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions(),
    ) { grants -> location.onPermissionResult(grants) }

    // Tracking cleanup belongs to the surface, not to the MapView: a
    // theme change recreates the view while the map stays displayed and
    // must preserve tracking; only leaving composition (list toggle,
    // screen exit) ends intent and stops updates.
    DisposableEffect(location) {
        onDispose {
            locationHolder.onSurfaceHidden()
            location.stop()
        }
    }

    LaunchedEffect(locationHolder.locateRequests) {
        if (locationHolder.consumeLocateRequest()) {
            location.requestLocate {
                // Permission is asked here and only here: on the explicit
                // tap, never at launch or when the map appears.
                permissionLauncher.launch(
                    arrayOf(
                        Manifest.permission.ACCESS_FINE_LOCATION,
                        Manifest.permission.ACCESS_COARSE_LOCATION,
                    ),
                )
            }
            // Already active: centre immediately on the known position.
            locationHolder.state.position?.let { position ->
                mapRef.value?.let { nativeMap ->
                    val zoom = maxOf(nativeMap.cameraPosition.zoom, 17.0)
                    nativeMap.animateCamera(
                        CameraUpdateFactory.newLatLngZoom(
                            LatLng(position.latitude, position.longitude), zoom))
                }
            }
        }
    }

    LaunchedEffect(locationHolder.stopRequests) {
        if (locationHolder.consumeStopRequest()) location.stop()
    }

    LaunchedEffect(locationHolder.centerRequests) {
        if (locationHolder.consumeCenterRequest()) {
            locationHolder.state.position?.let { position ->
                mapRef.value?.let { nativeMap ->
                    val zoom = maxOf(nativeMap.cameraPosition.zoom, 17.0)
                    nativeMap.animateCamera(
                        CameraUpdateFactory.newLatLngZoom(
                            LatLng(position.latitude, position.longitude), zoom))
                }
            }
        }
    }

    val view = remember(context, markers, dark) {
        MapLibre.getInstance(context.applicationContext)
        MapView(context).also { mapView ->
            mapView.onCreate(null)
            // The map sits inside a scrolling column: claim every touch
            // sequence so pinch/pan/rotation win over the parent scroll.
            mapView.setOnTouchListener { view, event ->
                when (event.actionMasked) {
                    MotionEvent.ACTION_DOWN, MotionEvent.ACTION_MOVE ->
                        view.parent?.requestDisallowInterceptTouchEvent(true)
                    MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL ->
                        view.parent?.requestDisallowInterceptTouchEvent(false)
                }
                false
            }
        }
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
                Lifecycle.Event.ON_RESUME -> if (!resumed) {
                    view.onResume(); resumed = true
                    // Foreground again: resume only if the user had asked
                    // for location; permission is rechecked inside.
                    if (locationHolder.desired) location.start()
                }
                Lifecycle.Event.ON_PAUSE -> { location.stop(); pause() }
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
                nativeMap.uiSettings.isDoubleTapGesturesEnabled = true
                nativeMap.uiSettings.isQuickZoomGesturesEnabled = true
                nativeMap.uiSettings.isTiltGesturesEnabled = false
                nativeMap.uiSettings.setCompassMargins(24, 24, 24, 24)
                bounds?.let {
                    nativeMap.cameraPosition = CameraPosition.Builder()
                        .target(LatLng(it.centerLatitude, it.centerLongitude))
                        .zoom(16.0)
                        .build()
                }
                nativeMap.addOnCameraMoveListener { if (!destroyed) cameraTick++ }
                nativeMap.addOnCameraIdleListener { if (!destroyed) cameraTick++ }
                nativeMap.addOnMapClickListener { tapped ->
                    // Nearest projected marker within a generous tolerance:
                    // pure arithmetic, immediate feedback ring, then sheet.
                    val screen = nativeMap.projection.toScreenLocation(tapped)
                    val candidates = markers.map { marker ->
                        val point = nativeMap.projection.toScreenLocation(
                            LatLng(marker.latitude, marker.longitude))
                        marker to PilotMapScreenPoint(point.x, point.y)
                    }
                    val tolerance = 40f * context.resources.displayMetrics.density
                    val hit = PilotLocalMapState.nearestMarkerId(
                        candidates, PilotMapScreenPoint(screen.x, screen.y), tolerance)
                    if (hit != null) {
                        tappedId = hit
                        select(hit)
                    }
                    hit != null
                }
                nativeMap.setStyle(Style.Builder().fromJson(pilotLocalMapStyle(markers, dark))) {
                    if (!destroyed) view.post { if (!destroyed) frame(nativeMap, animate = false) }
                }
                map = nativeMap
                mapRef.value = nativeMap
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
            val candidates = markers.map { marker ->
                val point = nativeMap.projection.toScreenLocation(
                    LatLng(marker.latitude, marker.longitude))
                marker to PilotMapScreenPoint(point.x, point.y)
            }
            val byId = markers.associateBy { it.itemId }
            val placements = PilotLocalMapState.placeLabels(
                candidates, nativeMap.cameraPosition.zoom,
                view.width, view.height, density.density)
            placements.forEach { placement ->
                val marker = byId[placement.itemId] ?: return@forEach
                Text(
                    marker.name,
                    color = labelColor,
                    fontSize = 10.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                    modifier = Modifier
                        .widthIn(max = 150.dp)
                        .offset { IntOffset(placement.x.roundToInt(), placement.y.roundToInt()) }
                        .background(labelBackground, RoundedCornerShape(4.dp))
                        .padding(horizontal = 4.dp, vertical = 1.dp),
                )
            }
            // Immediate tap feedback ring on the selected marker.
            tappedId?.let { id ->
                candidates.firstOrNull { it.first.itemId == id }?.let { (_, point) ->
                    Box(
                        Modifier
                            .offset {
                                IntOffset(
                                    point.x.roundToInt() - with(density) { 14.dp.roundToPx() },
                                    point.y.roundToInt() - with(density) { 14.dp.roundToPx() },
                                )
                            }
                            .size(28.dp)
                            .border(2.5.dp, Color(0xFFE54B28), CircleShape),
                    )
                }
            }
            // IMP-024 user dot with its accuracy radius, projected like
            // the labels. No line towards any marker: distance stays a
            // labelled straight line in text, never a drawn route.
            locationHolder.state.position?.let { position ->
                val point = nativeMap.projection.toScreenLocation(
                    LatLng(position.latitude, position.longitude))
                val accuracy = position.accuracyMetres
                if (accuracy != null && accuracy > 0.0) {
                    val north = nativeMap.projection.toScreenLocation(
                        LatLng(position.latitude + accuracy / 111_320.0, position.longitude))
                    // Euclidean screen distance: correct at any map
                    // rotation, unlike a single projected component.
                    val dx = point.x - north.x
                    val dy = point.y - north.y
                    val radiusPx = kotlin.math.sqrt(dx * dx + dy * dy)
                        .coerceAtMost(maxOf(view.width, view.height).toFloat())
                    if (radiusPx >= 6f) {
                        Box(
                            Modifier
                                .offset {
                                    IntOffset(
                                        (point.x - radiusPx).roundToInt(),
                                        (point.y - radiusPx).roundToInt(),
                                    )
                                }
                                .size(with(density) { (radiusPx * 2).toDp() })
                                .background(Color(0x332E7CD6), CircleShape)
                                .border(1.5.dp, Color(0xFF2E7CD6), CircleShape),
                        )
                    }
                }
                Box(
                    Modifier
                        .offset {
                            IntOffset(
                                point.x.roundToInt() - with(density) { 9.dp.roundToPx() },
                                point.y.roundToInt() - with(density) { 9.dp.roundToPx() },
                            )
                        }
                        .size(18.dp)
                        .background(Color(0xFF2E7CD6), CircleShape)
                        .border(2.5.dp, Color.White, CircleShape),
                )
                val heading = location.headingDegrees
                if (location.headingReliable && heading != null) {
                    Text(
                        "➤",
                        color = Color(0xFF2E7CD6),
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier
                            .offset {
                                IntOffset(
                                    point.x.roundToInt() - with(density) { 8.dp.roundToPx() },
                                    point.y.roundToInt() - with(density) { 30.dp.roundToPx() },
                                )
                            }
                            .rotate(
                                (heading - nativeMap.cameraPosition.bearing - 90.0).toFloat()),
                    )
                }
            }
            // North + scale repères, computed from the live projection.
            val origin = nativeMap.projection.fromScreenLocation(
                android.graphics.PointF(0f, view.height.toFloat()))
            val offsetPoint = nativeMap.projection.fromScreenLocation(
                android.graphics.PointF(with(density) { 72.dp.toPx() }, view.height.toFloat()))
            val metres = haversineMetres(origin, offsetPoint)
            Column(
                Modifier.align(Alignment.BottomEnd).padding(10.dp)
                    .background(labelBackground, RoundedCornerShape(4.dp))
                    .padding(horizontal = 6.dp, vertical = 3.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text("N ↑", color = labelColor, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                Box(Modifier.size(width = 72.dp, height = 3.dp)
                    .background(labelColor))
                Text("≈ ${metres.roundToInt()} m", color = labelColor, fontSize = 10.sp)
            }
        }
    }
}

private fun haversineMetres(a: LatLng, b: LatLng): Double {
    val earth = 6_371_000.0
    val dLat = Math.toRadians(b.latitude - a.latitude)
    val dLon = Math.toRadians(b.longitude - a.longitude)
    val h = kotlin.math.sin(dLat / 2) * kotlin.math.sin(dLat / 2) +
        kotlin.math.cos(Math.toRadians(a.latitude)) *
        kotlin.math.cos(Math.toRadians(b.latitude)) *
        kotlin.math.sin(dLon / 2) * kotlin.math.sin(dLon / 2)
    return 2 * earth * kotlin.math.asin(kotlin.math.sqrt(h))
}
