package apf.mobile.presentation.features.radar

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import apf.mobile.domain.ParkMapPoint
import apf.mobile.presentation.features.downloads.PilotLocationStateHolder

/** iOS radar surface (IMP-036): no qualified MapLibre dependency exists
 * on iOS yet — the same honest boundary as the pilot map. The surface
 * reports itself unavailable immediately and the screen shows its list,
 * which carries the same parks and the same actions. A locate request
 * is answered as explicitly unavailable, never with an invented
 * position. */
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
    LaunchedEffect(Unit) { onUnavailable() }
    LaunchedEffect(locationHolder.locateRequests) {
        if (locationHolder.consumeLocateRequest()) locationHolder.onUnavailable()
    }
}
