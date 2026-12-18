package apf.mobile.presentation.features.downloads

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier

/** iOS has no qualified MapLibre dependency yet (IMP-023): report the map
 * as explicitly unavailable so the equivalent local list is shown. No map
 * is invented and no unqualified dependency is added; qualifying MapLibre
 * iOS is a later lot. */
@Composable
internal actual fun PilotOfflineMapSurface(
    markers: List<PilotMapMarker>,
    dark: Boolean,
    recenterRequests: Int,
    onMarkerSelected: (String) -> Unit,
    onUnavailable: () -> Unit,
    modifier: Modifier,
) {
    LaunchedEffect(Unit) { onUnavailable() }
}
