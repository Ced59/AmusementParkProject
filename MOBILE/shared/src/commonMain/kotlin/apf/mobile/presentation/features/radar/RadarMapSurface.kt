package apf.mobile.presentation.features.radar

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import apf.mobile.domain.ParkMapPoint
import apf.mobile.presentation.features.downloads.PilotLocationStateHolder

/**
 * Platform surface of the world radar map (IMP-036). Android renders
 * MapLibre Native with the online OpenStreetMap style (see
 * [radarMapStyle]), the APF points and clusters as Compose overlays
 * projected from the live camera, the radius ring as a style layer, and
 * the foreground GPS of IMP-024 (the same holder and platform adapter:
 * permission only on the explicit locate tap, updates only while the
 * surface is composed in the foreground, position kept in memory, never
 * stored or sent). iOS has no qualified MapLibre dependency yet and
 * reports [onUnavailable] explicitly, so the screen shows its list —
 * the same parks, the same actions — instead of an invented map. The
 * location binding itself is separate ([RadarLocationBinding], screen
 * level) so it survives the map/list choice.
 *
 * [useCenterRequests] is a counter: each increment asks the surface to
 * report its current camera centre once through [onMapCenter]. GPS
 * fixes land in [locationHolder]; the screen decides whether one
 * becomes the search centre.
 */
@Composable
internal expect fun RadarMapSurface(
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
)
