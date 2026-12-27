package apf.mobile.presentation.features.downloads

import apf.mobile.presentation.designsystem.components.ApfAction
import apf.mobile.presentation.designsystem.components.ApfStatus
import apf.mobile.presentation.designsystem.theme.apfColors
import apf.mobile.resources.*
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.unit.Velocity
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.stringResource
import kotlin.math.roundToInt

/** Offline marker map section (IMP-023) with optional foreground GPS
 * (IMP-024): native map surface over a plain theme background, markers
 * from the verified pack only, visible data attribution, recentring on
 * the marker bounds, and an explicit failure message with the list as the
 * equivalent alternative. No tile, no plan, no network: see
 * [pilotLocalMapStyle] for the rights boundary.
 *
 * Location is requested only when the user taps "locate me" — never at
 * launch — stays in memory on the device, and stops when the user stops
 * it, the map is hidden or the app leaves the foreground. Distances are
 * straight-line only and are labelled as such, never as a route. */
@Composable
internal fun PilotOfflineMap(
    markers: List<PilotMapMarker>,
    locationHolder: PilotLocationStateHolder,
    onMarkerSelected: (String) -> Unit,
    onUnavailable: () -> Unit = {},
) {
    val locationState = locationHolder.state
    val dark = apfColors.paper.luminance() < 0.5f
    var failed by remember(markers) { mutableStateOf(false) }
    var recenterRequests by remember(markers) { mutableStateOf(0) }
    // The parent keeps the equivalent list visible when the map cannot run.
    LaunchedEffect(failed) { if (failed) onUnavailable() }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (markers.isEmpty()) {
            ApfStatus(stringResource(Res.string.pilot_map_no_markers))
        } else if (failed) {
            ApfStatus(stringResource(Res.string.pilot_map_unavailable))
            // The location controls leave with the surface: state the GPS
            // fallback explicitly too, without waiting for a tap that can
            // no longer happen (iOS equivalent-list case).
            ApfStatus(stringResource(Res.string.pilot_location_unavailable))
        } else {
            // Consume nested scroll at the map so the parent list cannot
            // steal pan/pinch gestures from the native surface.
            val mapScroll = remember {
                object : NestedScrollConnection {
                    override fun onPreScroll(available: Offset, source: NestedScrollSource) = available
                    override suspend fun onPreFling(available: Velocity) = available
                }
            }
            // IMP-033 accessibility: the native map surface is a single
            // element for assistive technologies — markers are not
            // individually reachable there. It therefore carries one
            // explicit description, and the equivalent list below stays
            // the fully usable path (same places, same actions).
            val mapDescription = stringResource(Res.string.pilot_map_description)
            PilotOfflineMapSurface(
                markers = markers,
                dark = dark,
                recenterRequests = recenterRequests,
                locationHolder = locationHolder,
                onMarkerSelected = onMarkerSelected,
                onUnavailable = { failed = true },
                modifier = Modifier.fillMaxWidth().height(520.dp).nestedScroll(mapScroll)
                    .semantics { contentDescription = mapDescription }
                    .testTag("pilot:local-map"),
            )
            Text(stringResource(Res.string.pilot_map_hint))
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                ApfAction(
                    stringResource(Res.string.pilot_map_recenter), true,
                    { recenterRequests++ }, primary = false,
                    modifier = Modifier.testTag("pilot:local-map-recenter"),
                )
                val locating = locationState.status == PilotLocationStatus.Locating ||
                    locationState.status == PilotLocationStatus.Active ||
                    locationState.status == PilotLocationStatus.NoFix
                if (locating) {
                    ApfAction(
                        stringResource(Res.string.pilot_location_stop), true,
                        { locationHolder.stop() }, primary = false,
                        modifier = Modifier.testTag("pilot:local-location-stop"),
                    )
                } else {
                    ApfAction(
                        stringResource(Res.string.pilot_location_locate), true,
                        { locationHolder.requestLocate() }, primary = false,
                        modifier = Modifier.testTag("pilot:local-location-locate"),
                    )
                }
            }
            if (locationState.status == PilotLocationStatus.Active) {
                ApfAction(
                    stringResource(Res.string.pilot_location_center), true,
                    { locationHolder.requestCenter() }, primary = false,
                    modifier = Modifier.testTag("pilot:local-location-center"),
                )
            }
            PilotLocationStatusText(locationState, markers)
        }
        Text(
            stringResource(Res.string.pilot_map_markers_count, markers.size),
            modifier = Modifier.testTag("pilot:local-map-count"),
        )
        Text(
            stringResource(Res.string.pilot_map_attribution),
            modifier = Modifier.testTag("pilot:local-map-attribution"),
        )
    }
}

/** Honest location status: precision radius, approximate grant, nearest
 * marker with its straight-line distance and cardinal direction, and the
 * explicit reminder that this is not a route. Refusal, switched-off
 * providers and missing fixes are stated without blocking map or list. */
@Composable
private fun PilotLocationStatusText(
    locationState: PilotLocationUiState,
    markers: List<PilotMapMarker>,
) {
    when (locationState.status) {
        PilotLocationStatus.Idle -> Unit
        PilotLocationStatus.Locating ->
            ApfStatus(stringResource(Res.string.pilot_location_searching))
        PilotLocationStatus.Denied ->
            ApfStatus(stringResource(Res.string.pilot_location_denied))
        PilotLocationStatus.ProviderOff ->
            ApfStatus(stringResource(Res.string.pilot_location_provider_off))
        PilotLocationStatus.NoFix ->
            ApfStatus(stringResource(Res.string.pilot_location_no_fix))
        PilotLocationStatus.Unavailable ->
            ApfStatus(stringResource(Res.string.pilot_location_unavailable))
        PilotLocationStatus.Active -> {
            val position = locationState.position ?: return
            val accuracy = position.accuracyMetres
            Text(
                if (accuracy != null) {
                    stringResource(Res.string.pilot_location_accuracy, accuracy.roundToInt())
                } else {
                    stringResource(Res.string.pilot_location_accuracy_unknown)
                },
                modifier = Modifier.testTag("pilot:local-location-accuracy"),
            )
            if (position.approximate) {
                Text(stringResource(Res.string.pilot_location_approximate))
            }
            PilotLocalLocationState.nearestMarker(position, markers)?.let { (marker, distance) ->
                Text(
                    stringResource(
                        Res.string.pilot_location_nearest,
                        marker.name,
                        pilotStraightLineDistance(distance),
                        pilotCardinalLabel(
                            PilotLocalLocationState.bearingDegrees(
                                position.latitude, position.longitude,
                                marker.latitude, marker.longitude,
                            ),
                        ),
                    ),
                    modifier = Modifier.testTag("pilot:local-location-nearest"),
                )
                Text(stringResource(Res.string.pilot_location_not_route))
            }
        }
    }
}

/** Localized straight-line distance: metres below one kilometre, then
 * kilometres with one decimal, always naming the straight line. */
@Composable
internal fun pilotStraightLineDistance(distanceMetres: Double): String =
    if (distanceMetres < 1000.0) {
        stringResource(Res.string.pilot_location_distance_m, distanceMetres.roundToInt())
    } else {
        val tenths = (distanceMetres / 100.0).roundToInt()
        stringResource(Res.string.pilot_location_distance_km, tenths / 10, tenths % 10)
    }

/** Localized eight-wind cardinal label for a bearing. */
@Composable
internal fun pilotCardinalLabel(bearingDegrees: Double): String =
    stringResource(
        when (PilotLocalLocationState.cardinalIndex(bearingDegrees)) {
            0 -> Res.string.pilot_direction_north
            1 -> Res.string.pilot_direction_north_east
            2 -> Res.string.pilot_direction_east
            3 -> Res.string.pilot_direction_south_east
            4 -> Res.string.pilot_direction_south
            5 -> Res.string.pilot_direction_south_west
            6 -> Res.string.pilot_direction_west
            else -> Res.string.pilot_direction_north_west
        },
    )

/** Platform native map. Android renders MapLibre Native offline and owns
 * the foreground location adapter (permission on explicit tap, updates
 * only while the map is visible and the app is in the foreground, user
 * dot with accuracy radius and a compass heading when the sensor is
 * reliable). iOS has no qualified MapLibre dependency yet and reports
 * [onUnavailable] explicitly so the equivalent list is shown instead of
 * an invented map. */
@Composable
internal expect fun PilotOfflineMapSurface(
    markers: List<PilotMapMarker>,
    dark: Boolean,
    recenterRequests: Int,
    locationHolder: PilotLocationStateHolder,
    onMarkerSelected: (String) -> Unit,
    onUnavailable: () -> Unit,
    modifier: Modifier,
)
