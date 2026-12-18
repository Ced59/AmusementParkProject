package apf.mobile.presentation.features.downloads

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier

/** iOS has no qualified MapLibre dependency yet (IMP-023): report the map
 * as explicitly unavailable so the equivalent local list is shown. No map
 * is invented and no unqualified dependency is added; qualifying MapLibre
 * iOS is a later lot. Foreground GPS (IMP-024) follows the same rule: a
 * locate request is answered as explicitly unavailable, never with an
 * invented position. */
@Composable
internal actual fun PilotOfflineMapSurface(
    markers: List<PilotMapMarker>,
    dark: Boolean,
    recenterRequests: Int,
    locationState: PilotLocationUiState,
    locateRequests: Int,
    centerOnUserRequests: Int,
    stopLocationRequests: Int,
    onLocationState: (PilotLocationUiState) -> Unit,
    onMarkerSelected: (String) -> Unit,
    onUnavailable: () -> Unit,
    modifier: Modifier,
) {
    LaunchedEffect(Unit) { onUnavailable() }
    LaunchedEffect(locateRequests) {
        if (locateRequests > 0) {
            onLocationState(PilotLocationUiState(PilotLocationStatus.Unavailable))
        }
    }
}
