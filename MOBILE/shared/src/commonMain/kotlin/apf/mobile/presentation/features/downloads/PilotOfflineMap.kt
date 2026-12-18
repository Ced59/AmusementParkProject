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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.stringResource

/** Offline marker map section (IMP-023): native map surface over a plain
 * theme background, markers from the verified pack only, visible data
 * attribution, recentring on the marker bounds, and an explicit failure
 * message with the list as the equivalent alternative. No tile, no plan,
 * no network: see [pilotLocalMapStyle] for the rights boundary. */
@Composable
internal fun PilotOfflineMap(
    markers: List<PilotMapMarker>,
    onMarkerSelected: (String) -> Unit,
    onUnavailable: () -> Unit = {},
) {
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
        } else {
            // Consume nested scroll at the map so the parent list cannot
            // steal pan/pinch gestures from the native surface.
            val mapScroll = remember {
                object : NestedScrollConnection {
                    override fun onPreScroll(available: Offset, source: NestedScrollSource) = available
                    override suspend fun onPreFling(available: Velocity) = available
                }
            }
            PilotOfflineMapSurface(
                markers = markers,
                dark = dark,
                recenterRequests = recenterRequests,
                onMarkerSelected = onMarkerSelected,
                onUnavailable = { failed = true },
                modifier = Modifier.fillMaxWidth().height(520.dp).nestedScroll(mapScroll).testTag("pilot:local-map"),
            )
            Text(stringResource(Res.string.pilot_map_hint))
            ApfAction(
                stringResource(Res.string.pilot_map_recenter), true,
                { recenterRequests++ }, primary = false,
                modifier = Modifier.testTag("pilot:local-map-recenter"),
            )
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

/** Platform native map. Android renders MapLibre Native offline; iOS has no
 * qualified MapLibre dependency yet and reports [onUnavailable] explicitly
 * so the equivalent list is shown instead of an invented map. */
@Composable
internal expect fun PilotOfflineMapSurface(
    markers: List<PilotMapMarker>,
    dark: Boolean,
    recenterRequests: Int,
    onMarkerSelected: (String) -> Unit,
    onUnavailable: () -> Unit,
    modifier: Modifier,
)
