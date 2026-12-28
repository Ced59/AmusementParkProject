package apf.mobile.presentation.features.radar

import android.Manifest
import android.view.MotionEvent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import apf.mobile.domain.ParkMapPoint
import apf.mobile.presentation.features.downloads.PilotForegroundLocation
import apf.mobile.presentation.features.downloads.PilotLocationStateHolder
import apf.mobile.presentation.features.radar.RadarMapState.centerLatitude
import apf.mobile.presentation.features.radar.RadarMapState.centerLongitude
import apf.mobile.presentation.features.radar.RadarMapState.isDegenerate
import kotlin.math.cos
import kotlin.math.roundToInt
import org.maplibre.android.MapLibre
import org.maplibre.android.camera.CameraPosition
import org.maplibre.android.camera.CameraUpdateFactory
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.android.maps.MapView
import org.maplibre.android.maps.Style
import org.maplibre.android.style.sources.GeoJsonSource

/** Android world radar map (IMP-036) on MapLibre Native 13.0.2: the
 * online OpenStreetMap raster style of [radarMapStyle], the radius ring
 * as a style source refreshed in place, and the APF points/clusters as
 * Compose overlays projected from the live camera — the same overlay
 * technique as the pilot map (no glyph source exists for native text
 * layers). Clustering itself is pure common code ([RadarMapState]); the
 * surface only draws its result and reports taps. The foreground GPS is
 * the IMP-024 adapter and holder, reused as-is: permission solely on
 * the explicit locate tap, updates only while composed in the
 * foreground, position in memory only. */
@Composable
internal actual fun RadarMapSurface(
    points: List<ParkMapPoint>,
    center: RadarCenter?,
    radiusKm: Int,
    dark: Boolean,
    locationHolder: PilotLocationStateHolder,
    useCenterRequests: Int,
    onPointSelected: (String) -> Unit,
    onMapCenter: (Double, Double) -> Unit,
    onUnavailable: () -> Unit,
    modifier: Modifier,
) {
    val context = LocalContext.current
    val owner = LocalLifecycleOwner.current
    val select by rememberUpdatedState(onPointSelected)
    val unavailable by rememberUpdatedState(onUnavailable)
    val latestPoints by rememberUpdatedState(points)
    val reportCenter by rememberUpdatedState(onMapCenter)
    var map by remember(dark) { mutableStateOf<MapLibreMap?>(null) }
    var style by remember(dark) { mutableStateOf<Style?>(null) }
    var cameraTick by remember(dark) { mutableStateOf(0) }
    var tappedId by remember(dark) { mutableStateOf<String?>(null) }
    var handledUseCenter by remember { mutableStateOf(0) }

    fun frameCenter(nativeMap: MapLibreMap, target: RadarCenter, radius: Int, view: MapView) {
        val deltaLat = radius / 111.32
        val deltaLon = (radius / (111.32 * cos(Math.toRadians(target.latitude)))).coerceAtMost(180.0)
        val viewport = RadarViewport(
            minLatitude = (target.latitude - deltaLat).coerceAtLeast(-90.0),
            minLongitude = (target.longitude - deltaLon).coerceAtLeast(-180.0),
            maxLatitude = (target.latitude + deltaLat).coerceAtMost(90.0),
            maxLongitude = (target.longitude + deltaLon).coerceAtMost(180.0),
        )
        val zoom = RadarMapState.zoomToFit(
            viewport, view.width.coerceAtLeast(1), view.height.coerceAtLeast(1))
        nativeMap.animateCamera(
            CameraUpdateFactory.newLatLngZoom(LatLng(target.latitude, target.longitude), zoom))
    }

    fun framePoints(nativeMap: MapLibreMap, view: MapView) {
        val bounds = RadarMapState.bounds(latestPoints) ?: return
        if (bounds.isDegenerate) {
            nativeMap.animateCamera(CameraUpdateFactory.newLatLngZoom(
                LatLng(bounds.centerLatitude, bounds.centerLongitude), 10.0))
        } else {
            val zoom = RadarMapState.zoomToFit(
                bounds, view.width.coerceAtLeast(1), view.height.coerceAtLeast(1))
            nativeMap.animateCamera(CameraUpdateFactory.newLatLngZoom(
                LatLng(bounds.centerLatitude, bounds.centerLongitude), zoom))
        }
    }

    // --- IMP-024 foreground location, reused: holder owns intent and
    // state, the platform adapter owns providers and sensors.
    val mapRef = remember { mutableStateOf<MapLibreMap?>(null) }
    val location = remember(context, locationHolder) {
        PilotForegroundLocation(context, locationHolder) { latitude, longitude ->
            mapRef.value?.let { nativeMap ->
                val zoom = maxOf(nativeMap.cameraPosition.zoom, 13.0)
                nativeMap.animateCamera(
                    CameraUpdateFactory.newLatLngZoom(LatLng(latitude, longitude), zoom))
            }
        }
    }
    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions(),
    ) { grants -> location.onPermissionResult(grants) }

    DisposableEffect(location) {
        onDispose {
            locationHolder.onSurfaceHidden()
            location.stop()
        }
    }

    LaunchedEffect(locationHolder.locateRequests) {
        if (locationHolder.consumeLocateRequest()) {
            location.requestLocate {
                permissionLauncher.launch(
                    arrayOf(
                        Manifest.permission.ACCESS_FINE_LOCATION,
                        Manifest.permission.ACCESS_COARSE_LOCATION,
                    ),
                )
            }
        }
    }

    LaunchedEffect(locationHolder.stopRequests) {
        if (locationHolder.consumeStopRequest()) location.stop()
    }

    LaunchedEffect(useCenterRequests) {
        if (useCenterRequests > handledUseCenter) {
            handledUseCenter = useCenterRequests
            map?.cameraPosition?.target?.let { target -> reportCenter(target.latitude, target.longitude) }
        }
    }

    val view = remember(context, dark) {
        MapLibre.getInstance(context.applicationContext)
        MapView(context).also { mapView ->
            mapView.onCreate(null)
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
                style = null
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
                nativeMap.cameraPosition = CameraPosition.Builder()
                    .target(LatLng(27.0, 8.0))
                    .zoom(2.0)
                    .build()
                nativeMap.addOnCameraMoveListener { if (!destroyed) cameraTick++ }
                nativeMap.addOnCameraIdleListener { if (!destroyed) cameraTick++ }
                nativeMap.addOnMapClickListener { tapped ->
                    val region = nativeMap.projection.visibleRegion.latLngBounds
                    val viewport = RadarViewport(
                        region.latitudeSouth, region.longitudeWest,
                        region.latitudeNorth, region.longitudeEast)
                    val elements = RadarMapState.elements(
                        latestPoints, viewport, nativeMap.cameraPosition.zoom)
                    val screen = nativeMap.projection.toScreenLocation(tapped)
                    val candidates = elements.map { element ->
                        val point = nativeMap.projection.toScreenLocation(
                            LatLng(element.latitude, element.longitude))
                        element to RadarScreenPoint(point.x, point.y)
                    }
                    val tolerance = 40f * context.resources.displayMetrics.density
                    val hit = RadarMapState.nearestElementId(
                        candidates, RadarScreenPoint(screen.x, screen.y), tolerance)
                    when (hit) {
                        is RadarMapElement.Single -> {
                            tappedId = hit.point.id
                            select(hit.point.id)
                            true
                        }
                        is RadarMapElement.Cluster -> {
                            nativeMap.animateCamera(CameraUpdateFactory.newLatLngZoom(
                                LatLng(hit.latitude, hit.longitude),
                                (nativeMap.cameraPosition.zoom + 2.0).coerceAtMost(17.0)))
                            true
                        }
                        null -> false
                    }
                }
                nativeMap.setStyle(Style.Builder().fromJson(radarMapStyle(center, radiusKm, dark))) { loaded ->
                    if (!destroyed) {
                        style = loaded
                        view.post {
                            if (!destroyed) {
                                val currentCenter = center
                                if (currentCenter != null) {
                                    frameCenter(nativeMap, currentCenter, radiusKm, view)
                                } else if (latestPoints.isNotEmpty()) {
                                    framePoints(nativeMap, view)
                                }
                            }
                        }
                    }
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

    // Ring refresh in place when the centre or the radius changes; the
    // style itself is not rebuilt.
    LaunchedEffect(style, center, radiusKm) {
        val current = style ?: return@LaunchedEffect
        (current.getSource(RADAR_RING_SOURCE) as? GeoJsonSource)
            ?.setGeoJson(radarRingGeoJson(center, radiusKm))
    }

    // Frame the chosen centre (and reframe on a radius change).
    LaunchedEffect(map, center, radiusKm) {
        val nativeMap = map ?: return@LaunchedEffect
        val target = center ?: return@LaunchedEffect
        frameCenter(nativeMap, target, radiusKm, view)
    }

    // No centre yet: frame the loaded points once per new point set.
    LaunchedEffect(map, points) {
        val nativeMap = map ?: return@LaunchedEffect
        if (center == null && points.isNotEmpty()) framePoints(nativeMap, view)
    }

    Box(modifier.clipToBounds()) {
        key(view) { AndroidView(factory = { view }, modifier = Modifier.matchParentSize()) }
        val nativeMap = map
        if (nativeMap != null) {
            val density = LocalDensity.current
            val labelBackground = if (dark) Color(0xCC0E1A33) else Color(0xCCFFFFFF)
            val labelColor = if (dark) Color(0xFFF5F5EC) else Color(0xFF17233F)
            // Read the tick so overlays follow pan/zoom/rotation.
            @Suppress("UNUSED_EXPRESSION") cameraTick
            val region = nativeMap.projection.visibleRegion.latLngBounds
            val viewport = RadarViewport(
                region.latitudeSouth, region.longitudeWest,
                region.latitudeNorth, region.longitudeEast)
            val elements = RadarMapState.elements(points, viewport, nativeMap.cameraPosition.zoom)
            val showLabels = nativeMap.cameraPosition.zoom >= 9.0 && elements.size <= 60
            elements.forEach { element ->
                val point = nativeMap.projection.toScreenLocation(
                    LatLng(element.latitude, element.longitude))
                when (element) {
                    is RadarMapElement.Single -> {
                        Box(
                            Modifier
                                .offset {
                                    IntOffset(
                                        point.x.roundToInt() - with(density) { 7.dp.roundToPx() },
                                        point.y.roundToInt() - with(density) { 7.dp.roundToPx() },
                                    )
                                }
                                .size(14.dp)
                                .background(Color(0xFFFF5A49), CircleShape)
                                .border(2.dp, Color.White, CircleShape),
                        )
                        if (showLabels) {
                            Text(
                                element.point.name,
                                color = labelColor,
                                fontSize = 10.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier
                                    .widthIn(max = 150.dp)
                                    .offset {
                                        IntOffset(
                                            point.x.roundToInt() - with(density) { 12.dp.roundToPx() },
                                            point.y.roundToInt() + with(density) { 9.dp.roundToPx() },
                                        )
                                    }
                                    .background(labelBackground, RoundedCornerShape(4.dp))
                                    .padding(horizontal = 4.dp, vertical = 1.dp),
                            )
                        }
                    }
                    is RadarMapElement.Cluster -> {
                        Box(
                            Modifier
                                .offset {
                                    IntOffset(
                                        point.x.roundToInt() - with(density) { 17.dp.roundToPx() },
                                        point.y.roundToInt() - with(density) { 17.dp.roundToPx() },
                                    )
                                }
                                .size(34.dp)
                                .background(Color(0xFFFFC21F), CircleShape)
                                .border(2.dp, Color(0xFF17233F), CircleShape),
                        ) {
                            Text(
                                element.points.size.toString(),
                                color = Color(0xFF17233F),
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                            )
                        }
                    }
                }
            }
            // Tap feedback ring on the selected park.
            tappedId?.let { id ->
                points.firstOrNull { it.id == id }?.let { selected ->
                    val point = nativeMap.projection.toScreenLocation(
                        LatLng(selected.latitude, selected.longitude))
                    Box(
                        Modifier
                            .offset {
                                IntOffset(
                                    point.x.roundToInt() - with(density) { 14.dp.roundToPx() },
                                    point.y.roundToInt() - with(density) { 14.dp.roundToPx() },
                                )
                            }
                            .size(28.dp)
                            .border(2.5.dp, Color(0xFFFF5A49), CircleShape),
                    )
                }
            }
            // User dot with its accuracy radius (IMP-024 rendering).
            locationHolder.state.position?.let { position ->
                val point = nativeMap.projection.toScreenLocation(
                    LatLng(position.latitude, position.longitude))
                val accuracy = position.accuracyMetres
                if (accuracy != null && accuracy > 0.0) {
                    val north = nativeMap.projection.toScreenLocation(
                        LatLng(position.latitude + accuracy / 111_320.0, position.longitude))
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
        }
    }
}
