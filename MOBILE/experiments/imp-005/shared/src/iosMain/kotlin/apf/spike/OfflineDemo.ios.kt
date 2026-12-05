package apf.spike

import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier

@Composable
internal actual fun rememberDemoInstaller(): OfflinePackInstaller? =
    remember { OfflinePackInstaller(IosPackDigest, IosOfflinePackStore()) }

@Composable
internal actual fun PlatformMapSurface(pack: DemoPack, modifier: Modifier) {
    Text("Carte MapLibre iOS pas encore liée. La liste locale des points reste accessible.")
}
