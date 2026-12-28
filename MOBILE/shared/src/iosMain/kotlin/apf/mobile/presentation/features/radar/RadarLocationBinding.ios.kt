package apf.mobile.presentation.features.radar

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import apf.mobile.presentation.features.downloads.PilotLocationStateHolder

/** iOS binding of the radar location holder (IMP-036): no qualified
 * location stack exists on iOS yet — a locate request is answered as
 * explicitly unavailable, never with an invented position (the same
 * honest boundary as the pilot map). */
@Composable
internal actual fun RadarLocationBinding(locationHolder: PilotLocationStateHolder) {
    LaunchedEffect(locationHolder.locateRequests) {
        if (locationHolder.consumeLocateRequest()) locationHolder.onUnavailable()
    }
    LaunchedEffect(locationHolder.stopRequests) {
        locationHolder.consumeStopRequest()
    }
}
