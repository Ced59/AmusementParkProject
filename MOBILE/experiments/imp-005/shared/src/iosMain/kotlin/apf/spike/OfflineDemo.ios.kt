package apf.spike

import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

// Explicitly unavailable until the native iOS adapters are linked and tested.
// No fake GPS, no network fallback, no claimed offline capability.
@Composable
internal actual fun rememberDemoInstaller(): OfflinePackInstaller? = null

@Composable
internal actual fun PlatformMapSurface(pack: DemoPack, modifier: Modifier) {
    Text("Carte native iOS non intégrée", modifier = modifier)
}

@Composable
internal actual fun PlatformLocationProbe() {
    Text("Adaptateur CoreLocation à intégrer — aucune position demandée.")
}
